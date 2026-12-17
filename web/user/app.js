// PYQora Student Web Portal — Main Application Controller
// 3-Column SaaS Workspace synced 100% with PYQora Android Firestore & Firebase AI Logic

import { initializeApp } from "https://www.gstatic.com/firebasejs/11.9.1/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  updateProfile,
  sendPasswordResetEmail,
  RecaptchaVerifier,
  signInWithPhoneNumber,
  signOut,
  onAuthStateChanged
} from "https://www.gstatic.com/firebasejs/11.9.1/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  query,
  where,
  onSnapshot,
  setDoc,
  updateDoc,
  deleteDoc,
  addDoc,
  getDoc,
  serverTimestamp,
  deleteField
} from "https://www.gstatic.com/firebasejs/11.9.1/firebase-firestore.js";

import {
  loadFirebaseConfig,
  saveFirebaseConfig,
  isFirebaseConfigured,
  extractConfigFromSnippet,
  initWebAppCheck
} from "../firebase-config.js";
import {
  resolvedSubBranches,
  resolvedSubjects,
  deduplicateSubjects,
  resolvedChapters,
  subjectsMatch,
  chaptersMatch
} from "../exam-catalog.js";
import { buildGuestExams, buildGuestQuestions } from "../guest-catalog.js";
import {
  icon,
  subjectIconName,
  renderMathText,
  extractOptionKeyAndBody,
  parseOptionSet,
  isStudentAnswerCorrect,
  findSimilarQuestions,
  matchQueryAgainstCatalog,
  parseSolutionIntoSteps
} from "./pyq-engine.js";
import {
  canConsumeAiQuota,
  getAiQuotaSummary,
  explainQuestionAI,
  streamQuestionChatAI,
  extractQuestionFromImageAI,
  generatePracticeDrillAI,
  fileToInlinePart
} from "./ai-service.js";
import {
  renderExploreSection,
  renderExamCatalogBrowser,
  renderPracticeSection,
  renderAiChatAndScanSection,
  renderProgressSection,
  renderBookmarksSection,
  renderNotesSection
} from "./views-secondary.js";

// ============================================================================
// APPLICATION STATE
// ============================================================================
const state = {
  cfg: loadFirebaseConfig(),
  firebaseApp: null,
  user: null,
  guestMode: false,
  profile: null,
  isAdmin: false,
  loadingData: true,

  // Firestore synced collections
  exams: [],
  questions: [],
  attempts: [],
  bookmarks: [],
  notes: [],
  chatSessions: [],
  activeChatSessionId: null,
  activeChatMessages: [],
  guestChatMessagesBySession: {},
  failedChatMessageIds: new Set(),

  // Navigation & drawers
  tab: "home", // home | explore | chat | practice | progress | bookmarks | notes
  mobileLeftOpen: false,
  mobileRightOpen: false,

  // Auth UI state
  authTab: "email",
  emailMode: "signin",
  authName: "",
  authEmail: "",
  authPassword: "",
  phoneCode: "+91",
  phoneNumber: "",
  phoneOtp: "",
  phoneOtpSent: false,
  authBusy: false,
  authError: "",
  authInfo: "",
  pendingProfileName: "",

  // Home / Workspace PYQ Filters & Active Question
  fYear: "All years",
  fSubject: "All subjects",
  fChapter: "All chapters",
  fType: "All types",
  fStatus: "All status",
  fKeyword: "",
  showAdvancedFilters: false,
  customQuestionQueue: null, // optional list when opened from search/bookmarks/similar
  activeQuestionIndex: 0,
  selectedAnswer: "",
  submitted: false,
  explanationTab: "ai", // ai | steps | concept | options | similar

  // AI Explanation Cache & Right Sidebar Mini-Chat
  explanationCache: {},
  explanationLoading: false,
  explanationError: "",
  rightChatInput: "",
  rightChatBusy: false,
  rightChatMessages: [], // per active question quick Q&A

  // Explore tab state
  exploreSubTab: "subjects",
  exploreOpenedSubject: null,
  exploreYearFilter: null,

  // Exam catalog browser state
  pickExamId: null,
  pickBranch: null,
  selectedCategoryId: "all",
  examSearch: "",

  // Practice Builder & Runner state
  pSubject: "All subjects",
  pChapter: "All chapters",
  pType: "All types",
  pYear: "All years",
  pStatus: "All status",
  pCount: 10,
  pTimed: false,
  pDuration: 15,
  pImmediate: true,
  practiceLoading: false,
  practiceSession: null,

  // Full AI Chat & Photo Scan state
  aiPageMode: "chat", // chat | scan
  chatInputDraft: "",
  chatImageFile: null,
  streamingChatText: null,
  chatError: "",
  scanFile: null,
  scanPreviewUrl: "",
  scanText: "",
  scanLoading: false,
  scanStep: "",
  scanError: "",
  scanResult: null,

  // Progress & Intelligence
  progressSubTab: "overview",
  intelTopic: "",

  // Bookmarks & Notes
  bmFilter: "All",
  noteSearch: "",

  // Modals & Popovers
  modal: null, // null | "search" | "profile" | "exam" | "note" | "report" | "config" | "plan" | "video"
  modalData: null,
  globalSearchQuery: "",
  showNotifications: false,
  notifRead: false
};

let auth = null;
let db = null;
let unsubs = [];
let chatMsgUnsub = null;
let practiceTimerId = null;
let recaptchaVerifier = null;
let phoneConfirmation = null;

const mount = document.getElementById("appMount");

// ============================================================================
// THEME, TOAST & SAFE DOM HELPERS
// ============================================================================
const savedTheme = localStorage.getItem("pyqora_theme") || "light";
document.documentElement.setAttribute("data-theme", savedTheme);

function toggleTheme() {
  const cur = document.documentElement.getAttribute("data-theme") || "light";
  const next = cur === "dark" ? "light" : "dark";
  document.documentElement.setAttribute("data-theme", next);
  localStorage.setItem("pyqora_theme", next);
  render();
}

function showToast(msg) {
  const t = document.getElementById("toast");
  if (!t) return;
  t.textContent = msg;
  t.classList.remove("hidden");
  clearTimeout(showToast._tm);
  showToast._tm = setTimeout(() => t.classList.add("hidden"), 3200);
}

function el(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (k === "class") node.className = v;
    else if (k.startsWith("on") && typeof v === "function") {
      node.addEventListener(k.slice(2).toLowerCase(), v);
    } else if (k === "value") node.value = v ?? "";
    else if (k === "selected") node.selected = Boolean(v);
    else if (k === "disabled") node.disabled = Boolean(v);
    else if (v !== null && v !== undefined && v !== false) {
      node.setAttribute(k, v === true ? "" : String(v));
    }
  }
  for (const c of children) {
    if (c === null || c === undefined || c === false) continue;
    node.appendChild(typeof c === "string" ? document.createTextNode(c) : c);
  }
  return node;
}

function mathBlock(className, text, style = "") {
  const d = document.createElement("div");
  if (className) d.className = className;
  if (style) d.style.cssText = style;
  renderMathText(d, text);
  return d;
}

// ============================================================================
// ACTIVE EXAM, BRANCH & QUESTION SCOPE HELPERS
// ============================================================================
function getActiveExam() {
  const pid = state.profile?.primaryExamId;
  if (!pid) return null;
  return state.exams.find(e => e.id === pid) || null;
}

function getActiveBranch(exam) {
  if (!exam) return null;
  const branches = resolvedSubBranches(exam);
  const b = state.profile?.primarySubBranch;
  if (!b || !branches.length) return null;
  return branches.find(x => x.toLowerCase() === b.toLowerCase()) || null;
}

function getScopedQuestions(exam, branch) {
  return state.questions.filter(q => {
    if (exam && q.examId !== exam.id) return false;
    if (branch && q.subBranch && q.subBranch.toLowerCase() !== branch.toLowerCase()) return false;
    return true;
  });
}

function getWorkspaceFilteredQuestions() {
  if (Array.isArray(state.customQuestionQueue) && state.customQuestionQueue.length) {
    return state.customQuestionQueue;
  }
  const exam = getActiveExam();
  const branch = getActiveBranch(exam);
  const scoped = getScopedQuestions(exam, branch);
  const solvedIds = new Set(state.attempts.map(a => a.questionId));
  const bmIds = new Set(state.bookmarks.map(b => b.questionId));
  const latestMap = new Map();
  state.attempts.forEach(a => {
    const prev = latestMap.get(a.questionId);
    if (!prev || (a.attemptedAt?.seconds || 0) >= (prev.attemptedAt?.seconds || 0)) {
      latestMap.set(a.questionId, a);
    }
  });
  const incorrectIds = new Set([...latestMap.values()].filter(a => !a.correct).map(a => a.questionId));
  const kw = state.fKeyword.trim().toLowerCase();

  return scoped.filter(q => {
    if (state.fYear !== "All years" && String(q.year) !== state.fYear) return false;
    if (state.fSubject !== "All subjects" && !subjectsMatch(q.subjectName, state.fSubject)) return false;
    if (state.fChapter !== "All chapters" && !chaptersMatch(q.topicName, state.fChapter)) return false;
    if (state.fType !== "All types" && String(q.questionType || "MCQ").toUpperCase() !== state.fType) return false;
    if (state.fStatus === "Unattempted" && solvedIds.has(q.id)) return false;
    if (state.fStatus === "Solved" && !solvedIds.has(q.id)) return false;
    if (state.fStatus === "Incorrect" && !incorrectIds.has(q.id)) return false;
    if (state.fStatus === "Bookmarked" && !bmIds.has(q.id)) return false;
    if (kw) {
      const hay = `${q.questionText || ""} ${q.topicName || ""} ${q.subjectName || ""} ${(q.conceptTags || []).join(" ")}`.toLowerCase();
      if (!hay.includes(kw)) return false;
    }
    return true;
  });
}

function getActiveQuestion() {
  if (state.tab === "practice" && state.practiceSession && !state.practiceSession.finished) {
    return state.practiceSession.questions[state.practiceSession.currentIndex] || null;
  }
  const list = getWorkspaceFilteredQuestions();
  if (!list.length) return null;
  const idx = Math.min(Math.max(0, state.activeQuestionIndex), list.length - 1);
  return list[idx] || null;
}

function resetSolver() {
  state.selectedAnswer = "";
  state.submitted = false;
  state.explanationError = "";
  state.rightChatMessages = [];
}

// ============================================================================
// FIREBASE INIT, AUTH & REAL-TIME LISTENERS
// ============================================================================
function clearRecaptcha() {
  if (recaptchaVerifier) {
    try { recaptchaVerifier.clear(); } catch {}
    recaptchaVerifier = null;
  }
  const host = document.getElementById("recaptcha-container");
  if (host) host.textContent = "";
}

function getRecaptchaVerifier() {
  if (!recaptchaVerifier) {
    recaptchaVerifier = new RecaptchaVerifier(auth, "recaptcha-container", {
      size: "invisible",
      "expired-callback": () => clearRecaptcha()
    });
  }
  return recaptchaVerifier;
}

function friendlyAuthError(err) {
  const code = err?.code || "";
  if (code === "auth/invalid-credential" || code === "auth/wrong-password") return "Incorrect email or password.";
  if (code === "auth/user-not-found") return "No account found with this email. Switch to Create Account.";
  if (code === "auth/email-already-in-use") return "This email is already registered. Please Sign In.";
  if (code === "auth/weak-password") return "Password must be at least 6 characters.";
  if (code === "auth/invalid-phone-number") return "Enter a valid phone number with country code (e.g. +919876543210).";
  if (code === "auth/invalid-verification-code") return "Incorrect OTP code. Please try again.";
  if (code === "auth/too-many-requests") return "Too many attempts. Please wait a minute and try again.";
  if (code === "auth/operation-not-allowed") return "Enable this sign-in method in Firebase Console → Authentication.";
  if (code === "auth/unauthorized-domain") return "Add this domain in Firebase Console → Authentication → Authorized domains.";
  return err?.message || "Authentication failed.";
}

function buildDefaultProfilePayload(user, overrides = {}) {
  const displayName = (
    state.pendingProfileName ||
    user.displayName ||
    user.phoneNumber ||
    (user.email ? user.email.split("@")[0] : "") ||
    "PYQora Student"
  ).trim().slice(0, 120);

  return {
    userId: user.uid,
    fullName: displayName || "PYQora Student",
    email: (user.email || "").slice(0, 200),
    selectedExamIds: [],
    onboardingCompleted: false,
    planTier: "free",
    aiCallsToday: 0,
    lastAiResetDate: new Date().toISOString().slice(0, 10),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

const GUEST_STORAGE_KEY = "pyqora_guest_workspace_v1";

function loadGuestSnapshot() {
  try {
    const raw = localStorage.getItem(GUEST_STORAGE_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

function saveGuestSnapshot() {
  if (!state.guestMode) return;
  try {
    localStorage.setItem(GUEST_STORAGE_KEY, JSON.stringify({
      profile: state.profile,
      attempts: state.attempts,
      bookmarks: state.bookmarks,
      notes: state.notes
    }));
  } catch { /* ignore quota errors */ }
}

function enterGuestMode() {
  const saved = loadGuestSnapshot();
  const today = new Date().toISOString().slice(0, 10);
  state.guestMode = true;
  state.user = null;
  state.isAdmin = false;
  state.loadingData = false;
  state.modal = null;
  state.authError = "";
  state.authInfo = "";
  state.exams = buildGuestExams();
  state.questions = buildGuestQuestions();
  state.profile = saved?.profile || {
    userId: "guest",
    fullName: "Guest Student",
    email: "",
    primaryExamId: "gate_cse",
    primarySubBranch: "CSE",
    selectedExamIds: ["gate_cse"],
    targetExamDate: "2027",
    onboardingCompleted: true,
    planTier: "free",
    aiCallsToday: 0,
    lastAiResetDate: today
  };
  state.attempts = Array.isArray(saved?.attempts) ? saved.attempts : [];
  state.bookmarks = Array.isArray(saved?.bookmarks) ? saved.bookmarks : [];
  state.notes = Array.isArray(saved?.notes) ? saved.notes : [];
  state.chatSessions = [];
  state.activeChatSessionId = null;
  state.activeChatMessages = [];
  state.guestChatMessagesBySession = {};
  resetSolver();
  showToast("Browsing in Guest Mode. Sign in anytime to sync across devices.");
  render();
}

function exitGuestMode() {
  state.guestMode = false;
  state.modal = null;
  state.profile = null;
  state.attempts = [];
  state.bookmarks = [];
  state.notes = [];
  state.chatSessions = [];
  state.activeChatSessionId = null;
  state.activeChatMessages = [];
  state.guestChatMessagesBySession = {};
  resetSolver();
  render();
}

function initFirebase() {
  const wantsGuest = new URLSearchParams(window.location.search).get("guest") === "1";
  if (!isFirebaseConfigured(state.cfg)) {
    if (wantsGuest) {
      enterGuestMode();
      return;
    }
    state.modal = "config";
    state.loadingData = false;
    render();
    return;
  }
  try {
    const app = initializeApp(state.cfg, "pyqora-web-" + Date.now());
    initWebAppCheck(app, state.cfg);
    state.firebaseApp = app;
    auth = getAuth(app);
    db = getFirestore(app, state.cfg.databaseId);

    if (wantsGuest && !auth.currentUser) {
      enterGuestMode();
    }

    onAuthStateChanged(auth, async (user) => {
      unsubs.forEach(u => { try { u(); } catch {} });
      unsubs = [];
      if (chatMsgUnsub) { try { chatMsgUnsub(); } catch {} chatMsgUnsub = null; }
      state.user = user;
      state.isAdmin = false;
      if (!user) {
        if (!state.guestMode) {
          state.profile = null;
          state.loadingData = false;
          render();
        }
        return;
      }
      state.guestMode = false;
      state.loadingData = true;
      render();
      attachUserListeners(user);
    });
  } catch (e) {
    showToast("Firebase init error: " + e.message);
    state.modal = "config";
    state.loadingData = false;
    render();
  }
}

function attachUserListeners(user) {
  const uid = user.uid;
  const profRef = doc(db, "users", uid);

  // Admin check (matches firestore.rules)
  if (user.email === "hatkeboyzktr012@gmail.com" && user.emailVerified) {
    state.isAdmin = true;
  } else {
    getDoc(doc(db, "admins", uid)).then(snap => {
      if (snap.exists()) { state.isAdmin = true; render(); }
    }).catch(() => {});
  }

  let examsLoaded = false;
  let questionsLoaded = false;
  const checkLoaded = () => {
    if (examsLoaded && questionsLoaded) {
      state.loadingData = false;
    }
  };

  unsubs.push(onSnapshot(profRef, async (snap) => {
    if (!snap.exists()) {
      try {
        await setDoc(profRef, buildDefaultProfilePayload(user));
        state.pendingProfileName = "";
      } catch (e) {
        showToast("Profile setup error: " + e.message);
      }
    } else {
      state.profile = snap.data();
      if (!state.profile.onboardingCompleted) {
        state.modal = "exam";
      }
      render();
    }
  }, (err) => showToast("Profile sync error: " + err.message)));

  unsubs.push(onSnapshot(query(collection(db, "exams"), where("active", "==", true)), (snap) => {
    state.exams = snap.docs
      .map(d => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (a.displayOrder ?? 99) - (b.displayOrder ?? 99));
    examsLoaded = true;
    checkLoaded();
    render();
  }, (err) => { examsLoaded = true; checkLoaded(); showToast("Exams load error: " + err.message); render(); }));

  unsubs.push(onSnapshot(query(collection(db, "questions"), where("verificationStatus", "==", "verified")), (snap) => {
    state.questions = snap.docs.map(d => ({ id: d.id, ...d.data() }));
    questionsLoaded = true;
    checkLoaded();
    render();
  }, (err) => { questionsLoaded = true; checkLoaded(); showToast("Questions load error: " + err.message); render(); }));

  unsubs.push(onSnapshot(collection(db, "users", uid, "attempts"), (snap) => {
    state.attempts = snap.docs.map(d => ({ id: d.id, ...d.data() }));
    render();
  }));

  unsubs.push(onSnapshot(collection(db, "users", uid, "bookmarks"), (snap) => {
    state.bookmarks = snap.docs.map(d => ({ id: d.id, ...d.data() }));
    render();
  }));

  unsubs.push(onSnapshot(collection(db, "users", uid, "notes"), (snap) => {
    state.notes = snap.docs
      .map(d => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (b.updatedAt?.seconds || 0) - (a.updatedAt?.seconds || 0));
    render();
  }));

  unsubs.push(onSnapshot(collection(db, "users", uid, "chat_sessions"), (snap) => {
    state.chatSessions = snap.docs
      .map(d => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (b.updatedAt?.seconds || 0) - (a.updatedAt?.seconds || 0));
    if (!state.activeChatSessionId && state.chatSessions.length) {
      selectChatSession(state.chatSessions[0].id);
    }
    render();
  }));
}

function selectChatSession(sessionId) {
  state.activeChatSessionId = sessionId;
  state.chatError = "";
  if (chatMsgUnsub) { try { chatMsgUnsub(); } catch {} chatMsgUnsub = null; }
  if (!sessionId) {
    state.activeChatMessages = [];
    render();
    return;
  }
  if (state.guestMode && !state.user) {
    state.activeChatMessages = [...(state.guestChatMessagesBySession[sessionId] || [])];
    render();
    return;
  }
  if (!state.user || !db) {
    state.activeChatMessages = [];
    render();
    return;
  }
  chatMsgUnsub = onSnapshot(collection(db, "users", state.user.uid, "chat_sessions", sessionId, "messages"), (snap) => {
    state.activeChatMessages = snap.docs
      .map(d => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (a.createdAt?.seconds || 0) - (b.createdAt?.seconds || 0));
    render();
  });
}

// ============================================================================
// FIRESTORE MUTATIONS (100% STRICT SCHEMA PARITY WITH ANDROID)
// ============================================================================
async function incrementAiUsage() {
  if (!state.profile) return;
  const today = new Date().toISOString().slice(0, 10);
  const nextCount = state.profile.lastAiResetDate === today
    ? Math.min(1000, Number(state.profile.aiCallsToday || 0) + 1)
    : 1;
  if (state.guestMode && !state.user) {
    state.profile = { ...state.profile, aiCallsToday: nextCount, lastAiResetDate: today };
    saveGuestSnapshot();
    return;
  }
  if (!state.user || !db) return;
  try {
    await updateDoc(doc(db, "users", state.user.uid), {
      aiCallsToday: nextCount,
      lastAiResetDate: today,
      updatedAt: serverTimestamp()
    });
  } catch { /* non-blocking */ }
}

async function saveExamSelection(exam, subBranch) {
  const applyWorkspaceReset = () => {
    state.fYear = "All years";
    state.fSubject = "All subjects";
    state.fChapter = "All chapters";
    state.fType = "All types";
    state.fStatus = "All status";
    state.fKeyword = "";
    state.customQuestionQueue = null;
    state.activeQuestionIndex = 0;
    state.exploreOpenedSubject = null;
    state.pickExamId = null;
    state.pickBranch = null;
    if (state.modal === "exam") state.modal = null;
    resetSolver();
    showToast(exam
      ? `Active exam set to ${exam.shortName}${subBranch ? " • " + subBranch : ""}`
      : "Switched to All Exams catalog");
    render();
  };

  if (state.guestMode && !state.user) {
    state.profile = {
      ...(state.profile || {}),
      primaryExamId: exam ? exam.id : null,
      primarySubBranch: exam && subBranch ? subBranch : null,
      selectedExamIds: exam ? [exam.id] : [],
      onboardingCompleted: true
    };
    saveGuestSnapshot();
    applyWorkspaceReset();
    return;
  }

  if (!state.user || !db) return;
  const profRef = doc(db, "users", state.user.uid);
  try {
    if (state.profile) {
      await updateDoc(profRef, {
        primaryExamId: exam ? exam.id : deleteField(),
        primarySubBranch: exam && subBranch ? subBranch : deleteField(),
        selectedExamIds: exam ? [exam.id] : [],
        onboardingCompleted: true,
        updatedAt: serverTimestamp()
      });
    } else {
      await setDoc(profRef, buildDefaultProfilePayload(state.user, {
        ...(exam ? { primaryExamId: exam.id, selectedExamIds: [exam.id] } : { selectedExamIds: [] }),
        ...(exam && subBranch ? { primarySubBranch: subBranch } : {}),
        onboardingCompleted: true
      }));
    }
    applyWorkspaceReset();
  } catch (e) {
    showToast("Could not update exam: " + e.message);
  }
}

async function saveProfileBasics(fullName, targetExamDate) {
  const cleanName = String(fullName || "").trim().slice(0, 120);
  if (!cleanName) return showToast("Name cannot be empty.");
  const cleanDate = String(targetExamDate || "").trim().slice(0, 40);

  if (state.guestMode && !state.user) {
    state.profile = {
      ...(state.profile || {}),
      fullName: cleanName,
      targetExamDate: cleanDate || null
    };
    saveGuestSnapshot();
    showToast("Guest profile updated locally.");
    render();
    return;
  }

  if (!state.user || !db) return;
  try {
    await updateDoc(doc(db, "users", state.user.uid), {
      fullName: cleanName,
      targetExamDate: cleanDate || deleteField(),
      updatedAt: serverTimestamp()
    });
    showToast("Profile updated.");
    render();
  } catch (e) {
    showToast("Could not update profile: " + e.message);
  }
}

async function recordAttempt(q, ans, correct, practiceMode = "viewer", timeTakenSeconds = 30, sessionId = null) {
  if (!q || q.verificationStatus === "ai_generated") return;
  const basePayload = {
    questionId: q.id,
    examId: q.examId,
    examShortName: String(q.examShortName || "Exam").slice(0, 30),
    subjectName: String(q.subjectName || "General").slice(0, 100),
    topicName: String(q.topicName || "General").slice(0, 120),
    selectedAnswer: String(ans || "").slice(0, 500),
    correct: Boolean(correct),
    timeTakenSeconds: Math.min(7200, Math.max(0, Math.round(timeTakenSeconds))),
    practiceMode: ["viewer", "untimed", "timed", "retry"].includes(practiceMode) ? practiceMode : "viewer"
  };
  if (sessionId) basePayload.sessionId = String(sessionId).slice(0, 128);

  if (state.guestMode && !state.user) {
    state.attempts = [
      {
        id: `guest_att_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
        ...basePayload,
        attemptedAt: { seconds: Math.floor(Date.now() / 1000) }
      },
      ...state.attempts
    ];
    saveGuestSnapshot();
    render();
    return;
  }

  if (!state.user || !db) return;
  try {
    await addDoc(collection(db, "users", state.user.uid, "attempts"), {
      ...basePayload,
      attemptedAt: serverTimestamp()
    });
  } catch (e) {
    showToast("Attempt save failed: " + e.message);
  }
}

async function toggleBookmark(q) {
  if (!q) return;
  const existing = state.bookmarks.find(b => b.questionId === q.id);

  if (state.guestMode && !state.user) {
    if (existing) {
      state.bookmarks = state.bookmarks.filter(b => b.questionId !== q.id);
      showToast("Removed from bookmarks");
    } else {
      state.bookmarks = [
        {
          id: q.id,
          questionId: q.id,
          examId: q.examId,
          examShortName: String(q.examShortName || "Exam").slice(0, 30),
          subjectName: String(q.subjectName || "General").slice(0, 100),
          topicName: String(q.topicName || "General").slice(0, 120),
          year: Math.min(2035, Math.max(1950, Number(q.year) || 2024)),
          questionSnippet: String(q.questionText || "").trim().slice(0, 380) || "Saved PYQ",
          folderTag: "High Yield",
          createdAt: { seconds: Math.floor(Date.now() / 1000) }
        },
        ...state.bookmarks
      ];
      showToast("Saved to bookmarks");
    }
    saveGuestSnapshot();
    render();
    return;
  }

  if (!state.user || !db) return;
  try {
    if (existing) {
      await deleteDoc(doc(db, "users", state.user.uid, "bookmarks", existing.id));
      showToast("Removed from bookmarks");
    } else {
      await setDoc(doc(db, "users", state.user.uid, "bookmarks", q.id), {
        questionId: q.id,
        examId: q.examId,
        examShortName: String(q.examShortName || "Exam").slice(0, 30),
        subjectName: String(q.subjectName || "General").slice(0, 100),
        topicName: String(q.topicName || "General").slice(0, 120),
        year: Math.min(2035, Math.max(1950, Number(q.year) || 2024)),
        questionSnippet: String(q.questionText || "").trim().slice(0, 380) || "Saved PYQ",
        folderTag: "High Yield",
        createdAt: serverTimestamp()
      });
      showToast("Saved to bookmarks");
    }
  } catch (e) {
    showToast("Bookmark error: " + e.message);
  }
}

async function saveStudyNote(noteId, title, noteText, linkedQuestion = null) {
  const cleanTitle = String(title || "").trim().slice(0, 160);
  const cleanBody = String(noteText || "").trim().slice(0, 5000);
  if (!cleanTitle || !cleanBody) return showToast("Enter both title and note content.");

  if (state.guestMode && !state.user) {
    const nowSec = Math.floor(Date.now() / 1000);
    if (noteId) {
      state.notes = state.notes.map(n => n.id === noteId ? {
        ...n,
        title: cleanTitle,
        noteText: cleanBody,
        topicName: linkedQuestion?.topicName ? String(linkedQuestion.topicName).slice(0, 120) : (n.topicName || null),
        updatedAt: { seconds: nowSec }
      } : n);
    } else {
      state.notes = [
        {
          id: `guest_note_${Date.now()}`,
          title: cleanTitle,
          noteText: cleanBody,
          ...(linkedQuestion ? {
            questionId: linkedQuestion.id,
            examShortName: String(linkedQuestion.examShortName || "").slice(0, 30),
            topicName: String(linkedQuestion.topicName || "").slice(0, 120)
          } : {}),
          createdAt: { seconds: nowSec },
          updatedAt: { seconds: nowSec }
        },
        ...state.notes
      ];
    }
    saveGuestSnapshot();
    state.modal = null;
    showToast("Study note saved locally.");
    render();
    return;
  }

  if (!state.user || !db) return;
  try {
    if (noteId) {
      const existingNote = state.notes.find(n => n.id === noteId);
      const resolvedTopic = linkedQuestion?.topicName
        ? String(linkedQuestion.topicName).slice(0, 120)
        : (existingNote?.topicName ? String(existingNote.topicName).slice(0, 120) : null);
      await updateDoc(doc(db, "users", state.user.uid, "notes", noteId), {
        title: cleanTitle,
        noteText: cleanBody,
        topicName: resolvedTopic,
        updatedAt: serverTimestamp()
      });
    } else {
      const payload = {
        title: cleanTitle,
        noteText: cleanBody,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp()
      };
      if (linkedQuestion) {
        payload.questionId = linkedQuestion.id;
        payload.examShortName = String(linkedQuestion.examShortName || "").slice(0, 30);
        payload.topicName = String(linkedQuestion.topicName || "").slice(0, 120);
      }
      await addDoc(collection(db, "users", state.user.uid, "notes"), payload);
    }
    state.modal = null;
    showToast("Study note saved.");
    render();
  } catch (e) {
    showToast("Could not save note: " + e.message);
  }
}

async function deleteStudyNote(noteId) {
  if (!noteId) return;
  if (state.guestMode && !state.user) {
    state.notes = state.notes.filter(n => n.id !== noteId);
    saveGuestSnapshot();
    showToast("Note deleted.");
    render();
    return;
  }
  if (!state.user || !db) return;
  try {
    await deleteDoc(doc(db, "users", state.user.uid, "notes", noteId));
    showToast("Note deleted.");
  } catch (e) {
    showToast("Delete error: " + e.message);
  }
}

async function submitQuestionReport(q, reason, details) {
  if (!q) return;
  if (state.guestMode && !state.user) {
    showToast("Sign in with an account to report a question.");
    return;
  }
  if (!state.user || !db) return;
  const cleanReason = String(reason || "").trim().slice(0, 120);
  if (!cleanReason) return showToast("Please provide a reason.");
  try {
    await addDoc(collection(db, "question_reports"), {
      userId: state.user.uid,
      questionId: q.id,
      examShortName: String(q.examShortName || "Exam").slice(0, 30),
      reason: cleanReason,
      details: String(details || "").trim().slice(0, 1000),
      status: "open",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
    state.modal = null;
    showToast("Report submitted for admin verification.");
    render();
  } catch (e) {
    showToast("Report error: " + e.message);
  }
}

// ============================================================================
// AI ACTIONS (GROUNDED EXPLANATION, RIGHT SIDEBAR CHAT, FULL CHAT, PHOTO SCAN)
// ============================================================================
async function requestAiExplanation(q) {
  if (!q) return;
  if (!canConsumeAiQuota(state.profile, state.isAdmin)) {
    state.explanationError = "Daily free AI explanation quota reached. Check Profile → Plan & Quotas.";
    render();
    return;
  }
  state.explanationLoading = true;
  state.explanationError = "";
  render();
  try {
    const similar = findSimilarQuestions(q, state.questions, 5);
    const res = await explainQuestionAI(state.firebaseApp, q, similar);
    state.explanationCache[q.id] = res;
    await incrementAiUsage();
  } catch (e) {
    state.explanationError = e?.message || "Could not generate AI explanation right now.";
  } finally {
    state.explanationLoading = false;
    render();
  }
}

async function sendRightSidebarPrompt(promptText) {
  const clean = String(promptText || "").trim();
  if (!clean || state.rightChatBusy) return;
  if (!canConsumeAiQuota(state.profile, state.isAdmin)) {
    showToast("Daily AI quota reached.");
    return;
  }
  const activeQ = getActiveQuestion();
  state.rightChatInput = "";
  state.rightChatMessages.push({ role: "user", content: clean });
  state.rightChatMessages.push({ role: "assistant", content: "Thinking..." });
  state.rightChatBusy = true;
  render();

  const replyIdx = state.rightChatMessages.length - 1;
  try {
    const cleanHistory = state.rightChatMessages
      .slice(0, -2)
      .filter(m => !m?.isError);
    const finalReply = await streamQuestionChatAI(state.firebaseApp, {
      questionContext: activeQ,
      history: cleanHistory,
      userPrompt: clean,
      onChunk: (accum) => {
        state.rightChatMessages[replyIdx].content = accum;
        const box = document.getElementById("rightMiniChatLog");
        if (box && box.lastElementChild) {
          renderMathText(box.lastElementChild, accum);
          box.scrollTop = box.scrollHeight;
        }
      }
    });
    state.rightChatMessages[replyIdx].content = finalReply;
    await incrementAiUsage();
  } catch (e) {
    state.rightChatMessages[replyIdx - 1].isError = true;
    state.rightChatMessages[replyIdx].isError = true;
    state.rightChatMessages[replyIdx].content = "Error: " + (e?.message || "AI service unavailable.");
  } finally {
    state.rightChatBusy = false;
    render();
  }
}

async function startOrOpenChatSession(question = null, initialPrompt = null) {
  const existing = question ? state.chatSessions.find(s => s.questionId === question.id) : null;
  let sessionId = existing?.id || null;

  if (state.guestMode && !state.user) {
    if (!sessionId) {
      sessionId = `guest_sess_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
      const nowSec = Math.floor(Date.now() / 1000);
      const title = question
        ? `${question.examShortName} ${question.year} • ${question.topicName}`.slice(0, 160)
        : "New PYQ Study Session";
      state.chatSessions = [
        {
          id: sessionId,
          title,
          lastMessagePreview: "",
          messageCount: 0,
          ...(question ? {
            questionId: question.id,
            examShortName: String(question.examShortName || "").slice(0, 30),
            questionSnapshot: String(question.questionText || "").slice(0, 3800)
          } : {}),
          createdAt: { seconds: nowSec },
          updatedAt: { seconds: nowSec }
        },
        ...state.chatSessions
      ];
      state.guestChatMessagesBySession[sessionId] = [];
    }
    state.tab = "chat";
    state.aiPageMode = "chat";
    selectChatSession(sessionId);
    render();
    if (initialPrompt) {
      state.chatInputDraft = initialPrompt;
      sendFullChatMessage();
    }
    return;
  }

  if (!state.user || !db) return;
  if (!sessionId) {
    const title = question
      ? `${question.examShortName} ${question.year} • ${question.topicName}`.slice(0, 160)
      : "New PYQ Study Session";
    const payload = {
      title,
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    };
    if (question) {
      payload.questionId = question.id;
      payload.examShortName = String(question.examShortName || "").slice(0, 30);
      payload.questionSnapshot = String(question.questionText || "").slice(0, 3800);
    }
    try {
      const ref = await addDoc(collection(db, "users", state.user.uid, "chat_sessions"), payload);
      sessionId = ref.id;
    } catch (e) {
      showToast("Could not create chat session: " + e.message);
      return;
    }
  }
  state.tab = "chat";
  state.aiPageMode = "chat";
  selectChatSession(sessionId);
  render();
  if (initialPrompt) {
    state.chatInputDraft = initialPrompt;
    sendFullChatMessage();
  }
}

async function sendFullChatMessage() {
  const prompt = state.chatInputDraft.trim();
  const imgFile = state.chatImageFile;
  if ((!prompt && !imgFile) || state.streamingChatText !== null) return;
  if (!canConsumeAiQuota(state.profile, state.isAdmin)) {
    state.chatError = "Daily AI quota reached.";
    render();
    return;
  }
  if (!state.firebaseApp) {
    state.chatError = "Firebase AI is unavailable because Firebase is not configured.";
    render();
    return;
  }

  state.chatError = "";
  const msgText = prompt || "Please analyze and solve the attached question image.";

  if (state.guestMode && !state.user) {
    let sessionId = state.activeChatSessionId;
    if (!sessionId) {
      sessionId = `guest_sess_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
      const nowSec = Math.floor(Date.now() / 1000);
      state.chatSessions = [
        {
          id: sessionId,
          title: (prompt || "Question Image Doubt").slice(0, 120),
          lastMessagePreview: "",
          messageCount: 0,
          createdAt: { seconds: nowSec },
          updatedAt: { seconds: nowSec }
        },
        ...state.chatSessions
      ];
      state.guestChatMessagesBySession[sessionId] = [];
      selectChatSession(sessionId);
    }

    state.chatInputDraft = "";
    state.chatImageFile = null;
    state.streamingChatText = "";
    const userMsgId = `guest_msg_${Date.now()}_u`;
    const listRef = state.guestChatMessagesBySession[sessionId] || (state.guestChatMessagesBySession[sessionId] = []);
    const historyBeforeSend = listRef.filter(m => m && !state.failedChatMessageIds.has(m.id));
    listRef.push({ id: userMsgId, role: "user", content: msgText.slice(0, 12000), hasImage: Boolean(imgFile) });
    state.activeChatMessages = [...listRef];
    render();

    try {
      const imagePart = imgFile ? await fileToInlinePart(imgFile) : null;
      const currentSess = state.chatSessions.find(s => s.id === sessionId);
      const linkedQ = currentSess?.questionId ? state.questions.find(q => q.id === currentSess.questionId) : null;
      const reply = await streamQuestionChatAI(state.firebaseApp, {
        questionContext: linkedQ,
        fallbackSnapshot: currentSess?.questionSnapshot || "",
        history: historyBeforeSend,
        userPrompt: msgText,
        imagePart,
        onChunk: (accum) => {
          state.streamingChatText = accum;
          render();
        }
      });
      const safeReply = String(reply || "").trim();
      if (!safeReply) {
        throw new Error("AI chat returned an empty response. Please try again.");
      }
      listRef.push({ id: `guest_msg_${Date.now()}_a`, role: "assistant", content: safeReply.slice(0, 12000), hasImage: false });
      state.activeChatMessages = [...listRef];
      state.chatSessions = state.chatSessions.map(s => s.id === sessionId ? {
        ...s,
        lastMessagePreview: safeReply.slice(0, 380),
        messageCount: listRef.length,
        updatedAt: { seconds: Math.floor(Date.now() / 1000) }
      } : s);
      await incrementAiUsage();
    } catch (e) {
      state.failedChatMessageIds.add(userMsgId);
      state.guestChatMessagesBySession[sessionId] = listRef.filter(m => m.id !== userMsgId);
      state.activeChatMessages = [...state.guestChatMessagesBySession[sessionId]];
      if (!state.chatInputDraft) state.chatInputDraft = msgText;
      state.chatError = e?.message || "AI chat failed. Please retry.";
    } finally {
      state.streamingChatText = null;
      render();
    }
    return;
  }

  if (!state.user || !db) return;
  let sessionId = state.activeChatSessionId;
  if (!sessionId) {
    const ref = await addDoc(collection(db, "users", state.user.uid, "chat_sessions"), {
      title: (prompt || "Question Image Doubt").slice(0, 120),
      lastMessagePreview: "",
      messageCount: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
    sessionId = ref.id;
    selectChatSession(sessionId);
  }

  state.chatInputDraft = "";
  state.chatImageFile = null;
  state.streamingChatText = "";
  render();

  const uid = state.user.uid;
  const sessRef = doc(db, "users", uid, "chat_sessions", sessionId);
  const msgsCol = collection(db, "users", uid, "chat_sessions", sessionId, "messages");

  let userMsgRef = null;
  try {
    // Snapshot prior history BEFORE persisting the new user turn so onSnapshot never duplicates it.
    const historyBeforeSend = (state.activeChatMessages || [])
      .filter(m => m && !state.failedChatMessageIds.has(m.id));
    const imagePart = imgFile ? await fileToInlinePart(imgFile) : null;
    userMsgRef = await addDoc(msgsCol, {
      role: "user",
      content: msgText.slice(0, 12000),
      hasImage: Boolean(imagePart),
      createdAt: serverTimestamp()
    });
    const currentSess = state.chatSessions.find(s => s.id === sessionId);
    const linkedQ = currentSess?.questionId ? state.questions.find(q => q.id === currentSess.questionId) : null;
    const prevCount = Number(currentSess?.messageCount || historyBeforeSend.length || 0);

    const reply = await streamQuestionChatAI(state.firebaseApp, {
      questionContext: linkedQ,
      fallbackSnapshot: currentSess?.questionSnapshot || "",
      history: historyBeforeSend,
      userPrompt: msgText,
      imagePart,
      onChunk: (accum) => {
        state.streamingChatText = accum;
        render();
      }
    });

    const safeReply = String(reply || "").trim();
    if (!safeReply) {
      throw new Error("AI chat returned an empty response. Please try again.");
    }
    await addDoc(msgsCol, {
      role: "assistant",
      content: safeReply.slice(0, 12000),
      hasImage: false,
      createdAt: serverTimestamp()
    });
    await updateDoc(sessRef, {
      title: (currentSess?.title || msgText).slice(0, 160),
      lastMessagePreview: safeReply.slice(0, 380),
      messageCount: Math.min(1000, prevCount + 2),
      updatedAt: serverTimestamp()
    });
    await incrementAiUsage();
  } catch (e) {
    if (userMsgRef?.id) {
      state.failedChatMessageIds.add(userMsgRef.id);
      await deleteDoc(userMsgRef).catch(() => {});
      if (!state.chatInputDraft) state.chatInputDraft = msgText;
    }
    state.chatError = e?.message || "AI chat failed. Please retry.";
  } finally {
    state.streamingChatText = null;
    render();
  }
}

async function runPhotoIdentifyPipeline() {
  if (!state.scanFile && state.scanText.trim().length < 5) {
    state.scanError = "Upload a photo or enter at least 5 characters of a question.";
    render();
    return;
  }
  if (!canConsumeAiQuota(state.profile, state.isAdmin)) {
    state.scanError = "Daily AI quota reached.";
    render();
    return;
  }
  state.scanLoading = true;
  state.scanError = "";
  state.scanResult = null;
  render();

  try {
    let vision = null;
    let queryText = state.scanText.trim();
    if (state.scanFile) {
      state.scanStep = "Running Vision OCR & equation extraction...";
      render();
      const part = await fileToInlinePart(state.scanFile);
      vision = await extractQuestionFromImageAI(state.firebaseApp, part);
      queryText = [vision.extractedText, queryText].filter(Boolean).join("\n").trim();
    }
    if (queryText.length < 5) {
      throw new Error("Could not extract a readable question. Try a clearer image or paste text.");
    }
    state.scanStep = "Matching against verified PYQ archive...";
    render();
    const matches = matchQueryAgainstCatalog(queryText, state.questions, null);
    const topMatch = matches[0] || null;
    const topStatus = topMatch ? topMatch.matchStatus : "none";

    state.scanStep = "Generating grounded AI explanation...";
    render();
    const targetQ = topMatch && topMatch.matchStatus === "exact"
      ? topMatch.question
      : { questionText: queryText, verificationStatus: "unverified" };
    const explanation = await explainQuestionAI(state.firebaseApp, targetQ, matches.slice(0, 5));
    await incrementAiUsage();

    state.scanResult = { vision, matches, topStatus, explanation };
  } catch (e) {
    state.scanError = e?.message || "Identification failed. Please try again.";
  } finally {
    state.scanLoading = false;
    state.scanStep = "";
    render();
  }
}

// ============================================================================
// PRACTICE SESSION ENGINE (Verified PYQ + Supplemental AI Drill)
// ============================================================================
function stopPracticeTimer() {
  if (practiceTimerId) {
    clearInterval(practiceTimerId);
    practiceTimerId = null;
  }
}

async function startPracticeSession(config) {
  stopPracticeTimer();
  if (config.aiGeneratedMode) {
    if (!canConsumeAiQuota(state.profile, state.isAdmin)) {
      showToast("Daily AI quota reached for supplemental drills.");
      return;
    }
    state.practiceLoading = true;
    render();
    try {
      const ex = state.exams.find(e => e.id === config.examId);
      const qs = await generatePracticeDrillAI(state.firebaseApp, {
        examName: ex?.shortName || "Competitive Exam",
        subjectName: config.subjectName === "All subjects" ? "Core Concepts" : config.subjectName,
        topicName: config.topicName === "All chapters" ? "Mixed High-Yield" : config.topicName,
        difficulty: "Medium",
        count: config.questionCount || 5
      });
      if (!qs.length) throw new Error("No questions generated. Please retry.");
      await incrementAiUsage();
      launchPracticeState(config, qs, true);
    } catch (e) {
      showToast(e?.message || "Could not generate AI drill.");
    } finally {
      state.practiceLoading = false;
      render();
    }
    return;
  }

  const solvedIds = new Set(state.attempts.map(a => a.questionId));
  const bmIds = new Set(state.bookmarks.map(b => b.questionId));
  const latestMap = new Map();
  state.attempts.forEach(a => {
    const prev = latestMap.get(a.questionId);
    if (!prev || (a.attemptedAt?.seconds || 0) >= (prev.attemptedAt?.seconds || 0)) latestMap.set(a.questionId, a);
  });
  const incorrectIds = new Set([...latestMap.values()].filter(a => !a.correct).map(a => a.questionId));

  const pool = state.questions.filter(q => {
    if (config.examId && q.examId !== config.examId) return false;
    if (config.subBranch && q.subBranch && q.subBranch.toLowerCase() !== config.subBranch.toLowerCase()) return false;
    if (config.subjectName && config.subjectName !== "All subjects" && !subjectsMatch(q.subjectName, config.subjectName)) return false;
    if (config.topicName && config.topicName !== "All chapters" && !chaptersMatch(q.topicName, config.topicName)) return false;
    if (config.yearFilter && Number(q.year) !== Number(config.yearFilter)) return false;
    if (config.questionTypeFilter && config.questionTypeFilter !== "All types" && String(q.questionType || "MCQ").toUpperCase() !== config.questionTypeFilter) return false;
    if (config.statusFilter === "Unattempted" && solvedIds.has(q.id)) return false;
    if (config.statusFilter === "Solved" && !solvedIds.has(q.id)) return false;
    if (config.statusFilter === "Incorrect" && !incorrectIds.has(q.id)) return false;
    if (config.statusFilter === "Bookmarked" && !bmIds.has(q.id)) return false;
    return true;
  });

  if (!pool.length) {
    showToast("No verified PYQs match those filters.");
    return;
  }
  const shuffled = [...pool].sort(() => Math.random() - 0.5);
  const picked = config.questionCount > 0 ? shuffled.slice(0, config.questionCount) : shuffled;
  launchPracticeState(config, picked, false);
}

function launchPracticeState(config, questions, isAiGenerated) {
  state.tab = "practice";
  state.practiceSession = {
    sessionId: `prac_${Date.now()}`,
    config,
    questions,
    isAiGenerated,
    currentIndex: 0,
    answers: {},
    submittedIds: new Set(),
    elapsedSeconds: 0,
    finished: false,
    activeTab: "question"
  };
  stopPracticeTimer();
  practiceTimerId = setInterval(() => {
    const s = state.practiceSession;
    if (!s || s.finished) { stopPracticeTimer(); return; }
    s.elapsedSeconds++;
    if (s.config.timedMode && s.elapsedSeconds >= s.config.durationMinutes * 60) {
      finishPracticeSession();
    } else if (state.tab === "practice") {
      // Lightweight timer display update without wiping input focus
      const timerPill = document.querySelector(".pill.mono.tabular");
      if (timerPill) {
        const secs = s.config.timedMode ? Math.max(0, s.config.durationMinutes * 60 - s.elapsedSeconds) : s.elapsedSeconds;
        const m = String(Math.floor(secs / 60)).padStart(2, "0");
        const r = String(secs % 60).padStart(2, "0");
        const last = timerPill.lastChild;
        if (last && last.nodeType === 3) last.textContent = `${m}:${r}`;
      }
    }
  }, 1000);
  render();
}

function selectPracticeAnswer(questionId, answer, submitForFeedback = true) {
  const s = state.practiceSession;
  if (!s || s.finished) return;
  s.answers[questionId] = answer;
  if (s.config.immediateFeedback && submitForFeedback && String(answer || "").trim()) {
    s.submittedIds.add(questionId);
  }
  render();
}

async function finishPracticeSession() {
  const s = state.practiceSession;
  if (!s || s.finished) return;
  stopPracticeTimer();
  s.finished = true;
  s.questions.forEach(q => s.submittedIds.add(q.id));
  render();

  if (!s.isAiGenerated) {
    const answered = s.questions.filter(q => Boolean(s.answers[q.id]?.trim()));
    const perQ = answered.length ? Math.max(1, Math.round(s.elapsedSeconds / answered.length)) : 1;
    for (const q of answered) {
      const ans = s.answers[q.id].trim();
      await recordAttempt(q, ans, isStudentAnswerCorrect(q, ans), s.config.timedMode ? "timed" : "untimed", perQ, s.sessionId);
    }
  }
}

function retryIncorrectPractice() {
  const s = state.practiceSession;
  if (!s) return;
  const wrong = s.questions.filter(q => {
    const ans = (s.answers[q.id] || "").trim();
    return ans && !isStudentAnswerCorrect(q, ans);
  });
  const targets = wrong.length ? wrong : s.questions.filter(q => !(s.answers[q.id] || "").trim());
  if (!targets.length) return showToast("All questions were answered correctly!");
  launchPracticeState({ ...s.config, timedMode: false, immediateFeedback: true }, targets, s.isAiGenerated);
}

function exitPracticeSession() {
  stopPracticeTimer();
  state.practiceSession = null;
  render();
}

// ============================================================================
// AUTH HANDLERS
// ============================================================================
async function handleEmailSubmit() {
  const email = state.authEmail.trim();
  const pass = state.authPassword;
  const name = state.authName.trim();
  if (!email || !pass) { state.authError = "Enter both email and password."; render(); return; }
  if (state.emailMode === "signup" && name.length < 2) { state.authError = "Enter your full name."; render(); return; }
  state.authBusy = true; state.authError = ""; state.authInfo = ""; render();
  try {
    if (state.emailMode === "signup") {
      state.pendingProfileName = name;
      const cred = await createUserWithEmailAndPassword(auth, email, pass);
      await updateProfile(cred.user, { displayName: name }).catch(() => {});
      showToast("Account created! Welcome to PYQora.");
    } else {
      await signInWithEmailAndPassword(auth, email, pass);
      showToast("Signed in successfully.");
    }
  } catch (e) {
    state.authError = friendlyAuthError(e);
  } finally {
    state.authBusy = false; render();
  }
}

async function handleForgotPassword() {
  const email = state.authEmail.trim();
  if (!email) { state.authError = "Enter your email first to receive a reset link."; render(); return; }
  state.authBusy = true; state.authError = ""; state.authInfo = ""; render();
  try {
    await sendPasswordResetEmail(auth, email);
    state.authInfo = `Reset link sent to ${email}. Check your inbox.`;
  } catch (e) {
    state.authError = friendlyAuthError(e);
  } finally {
    state.authBusy = false; render();
  }
}

async function handleSendOtp() {
  const raw = state.phoneNumber.trim().replace(/\s+/g, "");
  if (!raw) { state.authError = "Enter your mobile number."; render(); return; }
  const fullPhone = raw.startsWith("+") ? raw : `${state.phoneCode.trim() || "+91"}${raw}`;
  state.authBusy = true; state.authError = ""; state.authInfo = ""; render();
  try {
    phoneConfirmation = await signInWithPhoneNumber(auth, fullPhone, getRecaptchaVerifier());
    state.phoneOtpSent = true;
    state.authInfo = `OTP sent to ${fullPhone}.`;
  } catch (e) {
    clearRecaptcha();
    state.authError = friendlyAuthError(e);
  } finally {
    state.authBusy = false; render();
  }
}

async function handleVerifyOtp() {
  const code = state.phoneOtp.trim();
  if (code.length < 4 || !phoneConfirmation) { state.authError = "Enter the 6-digit OTP."; render(); return; }
  state.authBusy = true; state.authError = ""; render();
  try {
    if (state.authName.trim()) state.pendingProfileName = state.authName.trim();
    const cred = await phoneConfirmation.confirm(code);
    if (state.pendingProfileName && !cred.user.displayName) {
      await updateProfile(cred.user, { displayName: state.pendingProfileName }).catch(() => {});
    }
    state.phoneOtpSent = false; state.phoneOtp = ""; phoneConfirmation = null; clearRecaptcha();
    showToast("Signed in via Phone OTP.");
  } catch (e) {
    state.authError = friendlyAuthError(e);
  } finally {
    state.authBusy = false; render();
  }
}

async function handleGoogleSignIn() {
  state.authBusy = true; state.authError = ""; render();
  try {
    await signInWithPopup(auth, new GoogleAuthProvider());
  } catch (e) {
    state.authError = friendlyAuthError(e);
  } finally {
    state.authBusy = false; render();
  }
}

// ============================================================================
// UI RENDERERS — AUTH SCREEN
// ============================================================================
function renderAuthShell() {
  const formCard = el("div", { class: "auth-card" },
    el("div", { class: "row", style: "justify-content:center; margin-bottom:4px;" },
      el("div", { class: "brand-logo-wrap" }, el("img", { src: "../logo.png", alt: "PYQora" })),
      el("div", {},
        el("div", { class: "brand-title" }, "PYQora"),
        el("div", { class: "brand-tagline" }, "Verified PYQ Workspace")
      )
    ),
    el("div", { style: "text-align:center;" },
      el("h2", { style: "font-size:20px;" }, "Sign in to your study hub"),
      el("p", { class: "muted" }, "100% synced with your PYQora Android progress, bookmarks, notes, and AI chats.")
    ),
    el("div", { class: "segmented" },
      el("button", { class: state.authTab === "email" ? "active" : "", onClick: () => { state.authTab = "email"; state.authError = ""; render(); } }, "Email"),
      el("button", { class: state.authTab === "phone" ? "active" : "", onClick: () => { state.authTab = "phone"; state.authError = ""; render(); } }, "Phone OTP")
    ),
    state.authError ? el("div", { class: "alert-error" }, state.authError) : null,
    state.authInfo ? el("div", { class: "alert-info" }, state.authInfo) : null
  );

  if (state.authTab === "email") {
    if (state.emailMode === "signup") {
      formCard.appendChild(el("input", { type: "text", placeholder: "Full Name", value: state.authName, onInput: e => { state.authName = e.target.value; } }));
    }
    formCard.appendChild(el("input", { type: "email", placeholder: "Email address", value: state.authEmail, onInput: e => { state.authEmail = e.target.value; } }));
    formCard.appendChild(el("input", {
      type: "password",
      placeholder: "Password (min 6 chars)",
      value: state.authPassword,
      onInput: e => { state.authPassword = e.target.value; },
      onKeydown: e => { if (e.key === "Enter") handleEmailSubmit(); }
    }));
    formCard.appendChild(el("button", { class: "btn-primary", style: "width:100%;", disabled: state.authBusy, onClick: handleEmailSubmit },
      state.authBusy ? "Please wait..." : (state.emailMode === "signup" ? "Create Account" : "Sign In")
    ));
    formCard.appendChild(el("div", { class: "between" },
      el("button", {
        class: "btn-link",
        onClick: () => { state.emailMode = state.emailMode === "signin" ? "signup" : "signin"; state.authError = ""; render(); }
      }, state.emailMode === "signin" ? "Create new account" : "Have an account? Sign in"),
      state.emailMode === "signin" ? el("button", { class: "btn-link", onClick: handleForgotPassword }, "Forgot password?") : null
    ));
  } else {
    formCard.appendChild(el("input", { type: "text", placeholder: "Full Name (optional)", value: state.authName, onInput: e => { state.authName = e.target.value; } }));
    formCard.appendChild(el("div", { style: "display:grid; grid-template-columns:84px 1fr; gap:8px;" },
      el("input", { type: "text", value: state.phoneCode, onInput: e => { state.phoneCode = e.target.value; } }),
      el("input", { type: "tel", placeholder: "10-digit mobile number", value: state.phoneNumber, onInput: e => { state.phoneNumber = e.target.value; } })
    ));
    if (!state.phoneOtpSent) {
      formCard.appendChild(el("button", { class: "btn-primary", style: "width:100%;", disabled: state.authBusy, onClick: handleSendOtp }, state.authBusy ? "Sending..." : "Send OTP"));
    } else {
      formCard.appendChild(el("input", { type: "text", inputmode: "numeric", placeholder: "Enter 6-digit OTP", value: state.phoneOtp, onInput: e => { state.phoneOtp = e.target.value; }, onKeydown: e => { if (e.key === "Enter") handleVerifyOtp(); } }));
      formCard.appendChild(el("button", { class: "btn-primary", style: "width:100%;", disabled: state.authBusy, onClick: handleVerifyOtp }, state.authBusy ? "Verifying..." : "Verify OTP & Sign In"));
      formCard.appendChild(el("button", { class: "btn-link", onClick: () => { state.phoneOtpSent = false; state.phoneOtp = ""; clearRecaptcha(); render(); } }, "Change phone / Resend"));
    }
  }

  formCard.appendChild(el("div", { class: "divider" }, "or continue with"));
  formCard.appendChild(el("button", { style: "width:100%;", disabled: state.authBusy, onClick: handleGoogleSignIn }, "Continue with Google"));
  formCard.appendChild(el("button", { class: "btn-soft", style: "width:100%;", disabled: state.authBusy, onClick: enterGuestMode }, "Continue as Guest"));
  formCard.appendChild(el("div", { class: "between", style: "padding-top:6px;" },
    el("a", { href: "../", class: "muted", style: "text-decoration:none; font-weight:600;" }, "← Portal Home"),
    el("button", { class: "btn-link", onClick: () => { state.modal = "config"; render(); } }, "Firebase Setup")
  ));

  return el("div", { class: "auth-shell" },
    el("div", { class: "auth-hero-pane" },
      el("div", { class: "row" },
        el("div", { class: "brand-logo-wrap" }, el("img", { src: "../logo.png", alt: "PYQora" })),
        el("span", { class: "brand-title", style: "color:#fff; font-size:21px;" }, "PYQora")
      ),
      el("div", { class: "col", style: "max-width:480px; gap:18px;" },
        el("span", { class: "pill", style: "width:fit-content; background:rgba(21,94,239,0.22); color:#dbeafe; border-color:rgba(140,168,255,0.32);" }, "Android + Web Cloud Sync"),
        el("h1", { style: "color:#fff; font-size:40px; line-height:1.18;" }, "Master Previous Year Questions with Precision & AI."),
        el("p", { style: "color:#94a3b8; font-size:15px; line-height:1.65;" },
          "Solve verified JEE, GATE, NEET, UPSC, SSC, and Entrance PYQs with instant KaTeX equations, MSQ & NAT evaluation, topic trend analytics, and grounded AI explanations."
        )
      ),
      el("div", { class: "between", style: "font-size:12px; color:#94a3b8; padding-top:16px; border-top:1px solid #1e293b;" },
        el("span", {}, "PYQora Study Archive • Synced across devices"),
        el("span", { class: "mono" }, "Cloud Sync Active")
      )
    ),
    el("div", { class: "auth-form-pane" }, formCard)
  );
}

// ============================================================================
// UI RENDERERS — LEFT NAVIGATION SIDEBAR
// ============================================================================
function renderLeftSidebar(exam, branch, scopedQs) {
  const quota = getAiQuotaSummary(state.profile, state.isAdmin);
  const subjects = deduplicateSubjects([
    ...resolvedSubjects(exam, branch),
    ...scopedQs.map(q => q.subjectName)
  ]);

  const navItems = [
    { id: "home", label: "Home", ico: "home" },
    { id: "explore", label: "Explore PYQs", ico: "compass" },
    { id: "chat", label: "AI Chat", ico: "chat" },
    { id: "practice", label: "My Practice", ico: "practice" },
    { id: "progress", label: "Progress", ico: "chart" },
    { id: "bookmarks", label: "Bookmarks", ico: "bookmark", count: state.bookmarks.length || null },
    { id: "notes", label: "Notes", ico: "notes", count: state.notes.length || null }
  ];

  const examTitle = exam ? exam.name : "All Exams Mode";
  const examSub = exam
    ? (branch ? `${exam.shortName} • ${branch}` : `${exam.shortName} • ${scopedQs.length} PYQs`)
    : `${state.exams.length} exams available`;

  const sidebar = el("aside", { class: "left-sidebar" + (state.mobileLeftOpen ? " open" : ""), "aria-label": "Main navigation" },
    el("div", { class: "between" },
      el("a", { class: "brand-header", href: "../" },
        el("div", { class: "brand-logo-wrap" }, el("img", { src: "../logo.png", alt: "PYQora logo" })),
        el("div", {},
          el("div", { class: "brand-title" }, "PYQora"),
          el("div", { class: "brand-tagline" }, "Verified PYQ & AI Hub")
        )
      ),
      state.mobileLeftOpen
        ? el("button", { class: "btn-icon btn-ghost", onClick: () => { state.mobileLeftOpen = false; render(); } }, icon("close", "ico-sm"))
        : null
    ),

    // Primary Nav Menu
    el("nav", { class: "sidebar-nav" },
      ...navItems.map(item =>
        el("button", {
          class: "nav-item" + (state.tab === item.id ? " active" : ""),
          onClick: () => {
            state.tab = item.id;
            state.mobileLeftOpen = false;
            if (item.id === "explore") state.exploreOpenedSubject = null;
            render();
          }
        },
          icon(item.ico),
          el("span", {}, item.label),
          item.count ? el("span", { class: "nav-pill-count tabular" }, String(item.count)) : null
        )
      ),
      state.isAdmin ? el("a", {
        href: "../admin/",
        class: "nav-item",
        style: "text-decoration:none; margin-top:4px; color:var(--primary);"
      }, icon("shield"), el("span", {}, "Admin Panel ↗")) : null
    ),

    // Exam Switcher Card (My Exam)
    el("div", {},
      el("div", { class: "sidebar-section-label" }, "My Exam"),
      el("div", { class: "exam-switcher-card" },
        el("div", { class: "exam-switcher-top" },
          el("div", { class: "exam-badge-icon" }, icon("cap")),
          el("div", { style: "min-width:0; flex:1;" },
            el("div", { class: "exam-switcher-name", title: examTitle }, examTitle),
            el("div", { class: "exam-switcher-sub" }, examSub)
          )
        ),
        el("div", { class: "between" },
          el("span", { class: "muted", style: "font-size:11.5px;" }, state.profile?.targetExamDate ? `Target ${state.profile.targetExamDate}` : "Active scope"),
          el("button", {
            class: "btn-soft btn-sm",
            style: "padding:4px 10px; font-size:12px;",
            onClick: () => { state.modal = "exam"; state.mobileLeftOpen = false; render(); }
          }, "Change")
        )
      )
    ),

    // Dynamic Subjects Selector
    subjects.length ? el("div", {},
      el("div", { class: "sidebar-section-label" }, "Subjects"),
      el("div", { class: "sidebar-subjects" },
        ...subjects.slice(0, 12).map(subj => {
          const isActive = (state.tab === "home" && subjectsMatch(state.fSubject, subj)) ||
            (state.tab === "explore" && subjectsMatch(state.exploreOpenedSubject, subj));
          return el("button", {
            class: "subject-nav-btn" + (isActive ? " active" : ""),
            title: subj,
            onClick: () => {
              state.customQuestionQueue = null;
              state.mobileLeftOpen = false;
              if (state.tab === "explore") {
                state.exploreOpenedSubject = subj;
              } else {
                state.tab = "home";
                state.fSubject = subjectsMatch(state.fSubject, subj) ? "All subjects" : subj;
                state.fChapter = "All chapters";
                state.activeQuestionIndex = 0;
                resetSolver();
              }
              render();
            }
          },
            icon(subjectIconName(subj), "ico-sm"),
            el("span", { class: "subj-label" }, subj)
          );
        })
      )
    ) : null,

    // Bottom Plan / Daily AI Quota Card + Footer Links
    el("div", { class: "sidebar-quota-card" },
      el("div", { class: "sidebar-quota-head" },
        el("div", { class: "sidebar-quota-title" },
          icon("crown", "ico-sm"),
          state.isAdmin ? "Admin Plan" : (state.profile?.planTier === "premium" ? "PYQora Pro" : "Daily AI Quota")
        ),
        !quota.unlimited ? el("span", { class: "mono tabular", style: "font-size:11.5px; color:var(--text-secondary);" }, `${quota.used}/${quota.limit}`) : el("span", { class: "pill pill-emerald", style: "font-size:10.5px; padding:1px 6px;" }, "∞")
      ),
      !quota.unlimited ? el("div", { class: "progress-track", style: "height:6px;" },
        el("div", { class: "progress-fill blue", style: `width:${Math.min(100, Math.round((quota.used * 100) / Math.max(1, quota.limit)))}%` })
      ) : el("div", { class: "sidebar-quota-desc" }, "Unlimited grounded AI explanations, Vision OCR & drills."),
      el("button", {
        class: "btn-navy btn-sm",
        style: "width:100%;",
        onClick: () => { state.modal = "plan"; state.mobileLeftOpen = false; render(); }
      }, state.profile?.planTier === "premium" ? "View Plan Details" : "Upgrade to Premium")
    ),
    el("div", { class: "sidebar-footer-links" },
      el("button", {
        class: "nav-item",
        onClick: () => { state.modal = "profile"; state.mobileLeftOpen = false; render(); }
      }, icon("user", "ico-sm"), el("span", {}, state.guestMode && !state.user ? "Guest Profile & Sign In" : "Profile & Sync"))
    )
  );

  return sidebar;
}

// ============================================================================
// UI RENDERERS — TOP GLOBAL HEADER BAR
// ============================================================================
function renderTopBar(exam, branch) {
  const isDark = (document.documentElement.getAttribute("data-theme") || "light") === "dark";
  const fullName = state.profile?.fullName || state.user?.displayName || "Student";
  const initial = fullName.trim().charAt(0).toUpperCase() || "P";
  const targetYear = state.profile?.targetExamDate || "2027";
  const examTag = exam ? `${exam.shortName}${branch ? " " + branch : ""} ${targetYear}` : `All Exams ${targetYear}`;

  return el("header", { class: "top-bar" },
    el("div", { class: "topbar-left" },
      el("button", {
        class: "btn-icon mobile-menu-btn",
        "aria-label": "Open menu",
        onClick: () => { state.mobileLeftOpen = !state.mobileLeftOpen; render(); }
      }, icon("menu")),
      el("button", {
        class: "global-search-trigger",
        type: "button",
        onClick: () => { state.modal = "search"; render(); }
      },
        icon("search", "ico-sm"),
        el("span", { class: "global-search-text" }, "Search PYQs by topic, concept, or question..."),
        el("span", { class: "kbd-badge" }, "Ctrl K")
      )
    ),
    el("div", { class: "topbar-right" },
      el("button", {
        class: "btn-icon btn-ghost",
        title: isDark ? "Switch to Light Mode" : "Switch to Dark Mode",
        "aria-label": "Toggle color theme",
        onClick: toggleTheme
      }, icon(isDark ? "sun" : "moon")),

      el("div", { style: "position:relative;" },
        el("button", {
          class: "btn-icon btn-ghost notif-btn",
          title: "Study Updates",
          "aria-label": "Notifications",
          onClick: () => { state.showNotifications = !state.showNotifications; state.notifRead = true; render(); }
        },
          icon("bell"),
          !state.notifRead ? el("span", { class: "notif-dot" }) : null
        ),
        state.showNotifications ? renderNotificationsPopover(exam) : null
      ),

      el("button", {
        class: "profile-pill",
        type: "button",
        onClick: () => { state.modal = "profile"; state.showNotifications = false; render(); }
      },
        el("div", { class: "avatar-circle" },
          state.profile?.avatarUrl || state.user?.photoURL
            ? el("img", { src: state.profile?.avatarUrl || state.user?.photoURL, alt: fullName })
            : initial
        ),
        el("div", { class: "profile-meta" },
          el("span", { class: "profile-name" }, fullName),
          el("span", { class: "profile-exam" }, examTag)
        ),
        icon("chevDown", "ico-sm")
      )
    )
  );
}

function renderNotificationsPopover(exam) {
  const solvedCount = new Set(state.attempts.map(a => a.questionId)).size;
  return el("div", {
    class: "card col",
    style: "position:absolute; right:0; top:44px; width:300px; z-index:40; box-shadow:var(--shadow-lg); padding:14px;"
  },
    el("div", { class: "between" },
      el("strong", { style: "font-size:13.5px;" }, "Study Updates"),
      el("button", { class: "btn-link", onClick: () => { state.showNotifications = false; render(); } }, "Close")
    ),
    el("div", { class: "col-sm", style: "font-size:12.5px;" },
      el("div", { style: "padding:8px 10px; border-radius:9px; background:var(--bg); border:1px solid var(--border);" },
        el("strong", {}, "Cloud Sync Active"),
        el("div", { class: "muted" }, `${state.questions.length} verified PYQs live from Firestore.`)
      ),
      el("div", { style: "padding:8px 10px; border-radius:9px; background:var(--bg); border:1px solid var(--border);" },
        el("strong", {}, "Progress Snapshot"),
        el("div", { class: "muted" }, `${solvedCount} unique PYQs solved • ${state.bookmarks.length} bookmarked • ${state.notes.length} notes.`)
      ),
      exam ? el("div", { style: "padding:8px 10px; border-radius:9px; background:var(--primary-soft); color:var(--primary-on-soft);" },
        `Target workspace: ${exam.shortName}. Switch exam anytime via My Exam or Profile.`
      ) : null
    )
  );
}

// ============================================================================
// UI RENDERERS — HOME WORKSPACE (WELCOME BANNER + FILTER BAR + QUESTION + 5 TABS)
// ============================================================================
function renderHomeWorkspace(exam, branch, scopedQs) {
  const firstName = (state.profile?.fullName || state.user?.displayName || "Aspirant").split(" ")[0];
  const examShort = exam ? exam.shortName : "All Exams";
  const examDisplay = exam ? (branch ? `${exam.shortName} • ${branch}` : exam.shortName) : "All Exams";
  const targetYear = state.profile?.targetExamDate || "2027";

  const solvedIds = new Set(state.attempts.map(a => a.questionId));
  const solvedInScope = scopedQs.filter(q => solvedIds.has(q.id)).length;
  const overallPct = scopedQs.length ? Math.round((solvedInScope * 100) / scopedQs.length) : 0;

  const wrap = el("div", { class: "col" });

  const examAttempts = exam ? state.attempts.filter(a => a.examId === exam.id) : state.attempts;
  const correctAttempts = examAttempts.filter(a => a.correct).length;
  const accuracyPct = examAttempts.length ? Math.round((correctAttempts * 100) / examAttempts.length) : null;

  // 1. Welcome Header Banner + Primary Quick Actions
  wrap.appendChild(el("section", { class: "welcome-banner" },
    el("div", { style: "min-width:200px; flex:1;" },
      el("div", { class: "row", style: "margin-bottom:4px;" },
        el("span", { class: "pill pill-navy" }, `${examShort} ${targetYear}`),
        branch ? el("span", { class: "pill pill-blue" }, branch) : null
      ),
      el("h1", { class: "welcome-title" }, `Welcome back, ${firstName}!`),
      el("p", { class: "welcome-sub" }, `Continue your ${examDisplay} preparation with verified PYQs, structured derivations, and PYQora AI.`)
    ),
    el("div", { class: "welcome-actions" },
      el("button", {
        class: "btn-primary",
        onClick: () => { state.tab = "chat"; state.aiPageMode = "scan"; render(); }
      }, icon("camera", "ico-sm"), "Scan Photo PYQ"),
      el("button", {
        onClick: () => { state.tab = "practice"; render(); }
      }, icon("play", "ico-sm"), "Start Practice")
    )
  ));

  // 1b. 3-Column Academic KPI Strip
  wrap.appendChild(el("section", { class: "kpi-strip" },
    el("div", { class: "kpi-card" },
      el("span", { class: "kpi-label" }, "Verified PYQs Solved"),
      el("div", { class: "kpi-val tabular" }, `${solvedInScope}`),
      el("span", { class: "kpi-sub tabular" }, `of ${scopedQs.length} in ${examShort}`)
    ),
    el("div", { class: "kpi-card" },
      el("span", { class: "kpi-label" }, "Overall Accuracy"),
      el("div", { class: "kpi-val tabular" }, accuracyPct !== null ? `${accuracyPct}%` : "—"),
      el("span", { class: "kpi-sub tabular" }, examAttempts.length ? `${correctAttempts}/${examAttempts.length} attempts correct` : "Attempt PYQs to track accuracy")
    ),
    el("div", { class: "kpi-card" },
      el("div", { class: "between" },
        el("span", { class: "kpi-label" }, "Archive Readiness"),
        el("span", { class: "mono tabular", style: "font-size:12px; font-weight:600; color:var(--primary);" }, `${overallPct}%`)
      ),
      el("div", { class: "kpi-val tabular" }, `${overallPct}%`),
      el("div", { class: "progress-track" },
        el("div", { class: "progress-fill green", style: `width:${overallPct}%` })
      )
    )
  ));

  // Loading Skeleton while initial Firestore data arrives
  if (state.loadingData) {
    wrap.appendChild(el("div", { class: "card col" },
      el("div", { class: "skeleton", style: "height:28px; width:38%;" }),
      el("div", { class: "skeleton", style: "height:44px; width:100%;" }),
      el("div", { class: "skeleton", style: "height:180px; width:100%;" })
    ));
    return wrap;
  }

  // 2. Filter & Control Bar
  const subjects = ["All subjects", ...deduplicateSubjects([
    ...resolvedSubjects(exam, branch),
    ...scopedQs.map(q => q.subjectName)
  ])];
  if (!subjects.includes(state.fSubject)) state.fSubject = "All subjects";

  const chapterSubj = state.fSubject === "All subjects" ? null : state.fSubject;
  const chapters = ["All chapters", ...resolvedChapters(exam, chapterSubj, scopedQs).sort()];
  if (!chapters.includes(state.fChapter)) state.fChapter = "All chapters";

  const years = ["All years", ...[...new Set([
    ...scopedQs.map(q => q.year).filter(Boolean),
    ...(exam?.yearsAvailable || [])
  ])].sort((a, b) => b - a).map(String)];

  const filteredList = getWorkspaceFilteredQuestions();
  if (state.activeQuestionIndex >= filteredList.length) state.activeQuestionIndex = 0;

  const makeSel = (val, opts, onChange) => el("select", {
    onChange: e => {
      state.customQuestionQueue = null;
      onChange(e.target.value);
      state.activeQuestionIndex = 0;
      resetSolver();
      render();
    }
  }, ...opts.map(o => el("option", { value: o, selected: o === val }, o === "NUMERICAL" ? "NAT / Numerical" : o)));

  wrap.appendChild(el("div", { class: "col", style: "gap:10px;" },
    el("div", { class: "section-head" },
      el("h2", {}, `Explore ${examShort} PYQs`),
      el("div", { class: "row" },
        state.customQuestionQueue ? el("button", {
          class: "btn-soft btn-sm",
          onClick: () => { state.customQuestionQueue = null; state.activeQuestionIndex = 0; resetSolver(); render(); }
        }, icon("close", "ico-sm"), "Exit Custom Queue") : null,
        el("button", {
          class: "btn-ghost btn-sm",
          onClick: () => { state.tab = "explore"; render(); }
        }, "Chapter Progress Grid →")
      )
    ),
    el("div", { class: "filter-bar" },
      el("button", {
        class: "btn-sm",
        style: "padding:8px 12px;",
        title: "Switch Exam / Sub-Branch",
        onClick: () => { state.modal = "exam"; render(); }
      }, icon("cap", "ico-sm"), examDisplay, icon("chevDown", "ico-sm")),
      makeSel(state.fYear, years, v => { state.fYear = v; }),
      makeSel(state.fSubject, subjects, v => { state.fSubject = v; state.fChapter = "All chapters"; }),
      makeSel(state.fChapter, chapters, v => { state.fChapter = v; }),
      el("button", {
        class: "btn-primary",
        style: "padding:8px 16px;",
        onClick: () => { state.modal = "search"; render(); }
      }, icon("search", "ico-sm"), "Search"),
      el("button", {
        class: "btn-icon" + (state.showAdvancedFilters ? " btn-soft" : ""),
        title: "Advanced filters (Type, Status, Keyword)",
        onClick: () => { state.showAdvancedFilters = !state.showAdvancedFilters; render(); }
      }, icon("sliders", "ico-sm")),
      el("button", {
        style: "padding:8px 13px;",
        disabled: filteredList.length < 2,
        onClick: () => {
          const nextIdx = Math.floor(Math.random() * filteredList.length);
          state.activeQuestionIndex = nextIdx === state.activeQuestionIndex ? (nextIdx + 1) % filteredList.length : nextIdx;
          resetSolver();
          render();
          showToast("Shuffled to a fresh PYQ");
        }
      }, icon("shuffle", "ico-sm"), "Shuffle")
    ),
    state.showAdvancedFilters ? el("div", { class: "filter-advanced-row" },
      makeSel(state.fType, ["All types", "MCQ", "MSQ", "NUMERICAL", "TEXT"], v => { state.fType = v; }),
      makeSel(state.fStatus, ["All status", "Unattempted", "Solved", "Incorrect", "Bookmarked"], v => { state.fStatus = v; }),
      el("input", {
        type: "search",
        placeholder: "Filter by keyword or concept tag...",
        value: state.fKeyword,
        onInput: e => { state.customQuestionQueue = null; state.fKeyword = e.target.value; state.activeQuestionIndex = 0; resetSolver(); render(); }
      }),
      el("button", {
        class: "btn-sm",
        onClick: () => {
          state.fYear = "All years"; state.fSubject = "All subjects"; state.fChapter = "All chapters";
          state.fType = "All types"; state.fStatus = "All status"; state.fKeyword = "";
          state.customQuestionQueue = null; state.activeQuestionIndex = 0; resetSolver(); render();
        }
      }, "Reset")
    ) : null
  ));

  // 3. Active Question Card + Tabbed Explanation Card
  const activeQ = filteredList[state.activeQuestionIndex] || null;
  if (!activeQ) {
    wrap.appendChild(el("div", { class: "card col", style: "align-items:center; text-align:center; padding:36px 20px;" },
      el("div", { class: "exam-badge-icon", style: "width:48px; height:48px;" }, icon("compass", "ico-lg")),
      el("h3", {}, "No matching verified PYQs found"),
      el("p", { class: "muted", style: "max-width:440px;" },
        scopedQs.length
          ? "Try resetting your Year, Subject, Chapter, or Status filters to see available questions."
          : `No verified papers are published for ${examDisplay} yet. Switch Exam or use Photo PYQ Scanner / AI Practice.`
      ),
      el("div", { class: "row" },
        scopedQs.length ? el("button", {
          class: "btn-primary",
          onClick: () => {
            state.fYear = "All years"; state.fSubject = "All subjects"; state.fChapter = "All chapters";
            state.fType = "All types"; state.fStatus = "All status"; state.fKeyword = "";
            state.customQuestionQueue = null; state.activeQuestionIndex = 0; resetSolver(); render();
          }
        }, "Reset Filters") : el("button", { class: "btn-primary", onClick: () => { state.modal = "exam"; render(); } }, "Switch Exam"),
        el("button", { class: "btn-soft", onClick: () => { state.tab = "chat"; state.aiPageMode = "scan"; render(); } }, icon("camera", "ico-sm"), "Scan Photo PYQ")
      )
    ));
  } else {
    wrap.appendChild(renderActiveQuestionCard(activeQ, state.activeQuestionIndex, filteredList.length));
    wrap.appendChild(renderExplanationTabsCard(activeQ));
  }

  // 4. Quick Subject Progress & Continue Chapters Strip below the solver
  if (scopedQs.length > 0 && subjects.length > 1) {
    const subjRow = el("div", { class: "grid-3" });
    subjects.slice(1, 7).forEach(subj => {
      const sQs = scopedQs.filter(q => subjectsMatch(q.subjectName, subj));
      const sSolved = sQs.filter(q => solvedIds.has(q.id)).length;
      const pct = sQs.length ? Math.round((sSolved * 100) / sQs.length) : 0;
      subjRow.appendChild(el("div", {
        class: "subject-card",
        onClick: () => { state.exploreOpenedSubject = subj; state.tab = "explore"; render(); }
      },
        el("div", { class: "between" },
          el("strong", { style: "font-size:13.5px;" }, subj),
          el("span", { class: "pill pill-blue tabular", style: "font-size:11px;" }, `${pct}%`)
        ),
        el("div", { class: "progress-track" }, el("div", { class: "progress-fill", style: `width:${pct}%` })),
        el("span", { class: "muted tabular", style: "font-size:12px;" }, `${sSolved}/${sQs.length} PYQs solved`)
      ));
    });
    wrap.appendChild(el("div", { class: "col", style: "margin-top:6px;" },
      el("div", { class: "between" },
        el("h3", {}, "Subject Mastery"),
        el("button", { class: "btn-link", onClick: () => { state.tab = "explore"; state.exploreOpenedSubject = null; render(); } }, "View all subjects & chapters →")
      ),
      subjRow
    ));
  }

  return wrap;
}

function renderActiveQuestionCard(q, index, total) {
  const qType = String(q.questionType || "MCQ").trim().toUpperCase();
  const isMsq = qType === "MSQ";
  const isChoice = (qType === "MCQ" || isMsq) && Array.isArray(q.options) && q.options.length > 0;
  const isBookmarked = state.bookmarks.some(b => b.questionId === q.id);
  const selectedSet = parseOptionSet(state.selectedAnswer);
  const officialSet = parseOptionSet(q.officialAnswer);

  const card = el("article", { class: "question-card" },
    // Top Meta Row
    el("div", { class: "q-meta-bar" },
      el("div", { class: "q-meta-tags" },
        el("span", { class: "pill pill-navy" }, q.examShortName || "PYQ"),
        el("span", { class: "pill mono tabular" }, `${q.year || ""}${q.shift ? ` · ${q.shift}` : ""}`),
        el("span", { class: "pill pill-blue" }, q.subjectName),
        el("span", { class: "pill" }, q.topicName),
        el("span", { class: "pill " + (isMsq ? "pill-amber" : "") }, qType === "NUMERICAL" ? "NAT" : qType)
      ),
      el("div", { class: "q-meta-actions" },
        el("div", { class: "q-pager tabular" },
          el("button", {
            disabled: index <= 0,
            title: "Previous PYQ",
            onClick: () => { state.activeQuestionIndex = Math.max(0, index - 1); resetSolver(); render(); }
          }, icon("chevLeft", "ico-sm")),
          el("span", { style: "padding:0 5px;" }, `${index + 1} / ${total}`),
          el("button", {
            disabled: index >= total - 1,
            title: "Next PYQ",
            onClick: () => { state.activeQuestionIndex = Math.min(total - 1, index + 1); resetSolver(); render(); }
          }, icon("chevRight", "ico-sm"))
        ),
        el("button", {
          class: "btn-sm" + (isBookmarked ? " btn-soft" : ""),
          onClick: () => toggleBookmark(q)
        }, icon(isBookmarked ? "bookmarkFilled" : "bookmark", "ico-sm"), isBookmarked ? "Bookmarked" : "Bookmark"),
        el("button", {
          class: "btn-icon btn-sm",
          title: "Attach personal study note",
          onClick: () => openNoteModal(null, q)
        }, icon("notes", "ico-sm")),
        el("button", {
          class: "btn-icon btn-sm",
          title: "Report question issue",
          onClick: () => { state.modal = "report"; state.modalData = q; render(); }
        }, icon("flag", "ico-sm"))
      )
    ),

    // Question Stem with KaTeX Math
    mathBlock("q-stem", q.questionText),
    q.imageUrl ? el("img", { src: q.imageUrl, alt: "Question figure", class: "q-stem-image" }) : null,
    isMsq && isChoice ? el("div", { class: "msq-banner" }, icon("checkCircle", "ico-sm"), "MSQ • Select one or more options") : null
  );

  // Interactive Options or Numerical/Text Input
  if (isChoice) {
    const optList = el("div", { class: "options-list" });
    q.options.forEach((rawOpt, idx) => {
      const { key, body } = extractOptionKeyAndBody(rawOpt, idx);
      const isSel = isMsq ? selectedSet.has(key) : state.selectedAnswer.trim().toUpperCase() === key;
      const isOff = officialSet.has(key);

      let cls = "option-item";
      if (state.submitted && isOff) cls += " correct";
      else if (state.submitted && isSel && !isOff) cls += " wrong";
      else if (isSel) cls += " selected";

      optList.appendChild(el("button", {
        class: cls,
        disabled: state.submitted,
        onClick: () => {
          if (isMsq) {
            const next = new Set(selectedSet);
            if (next.has(key)) next.delete(key); else next.add(key);
            state.selectedAnswer = [...next].sort().join(", ");
          } else {
            state.selectedAnswer = key;
          }
          render();
        }
      },
        isMsq ? el("span", { class: "opt-checkbox" }, isSel ? "✓" : "") : null,
        el("span", { class: "opt-letter" + (isMsq ? " square" : "") }, key),
        mathBlock("opt-body", body),
        state.submitted && isOff ? el("span", { class: "opt-status-ico" }, icon("checkCircle")) : null,
        state.submitted && isSel && !isOff ? el("span", { class: "opt-status-ico" }, icon("xCircle")) : null
      ));
    });
    card.appendChild(optList);
  } else {
    card.appendChild(el("input", {
      type: "text",
      placeholder: qType === "NUMERICAL" ? "Type numerical answer (NAT)..." : "Type your answer...",
      value: state.selectedAnswer,
      disabled: state.submitted,
      onInput: e => { state.selectedAnswer = e.target.value; },
      onKeydown: e => {
        if (e.key === "Enter" && !state.submitted && state.selectedAnswer.trim()) {
          submitActiveQuestion(q);
        }
      }
    }));
  }

  // Action Bar or Verified Result Banner
  if (!state.submitted) {
    const selDisplay = [...selectedSet].sort().join(", ");
    card.appendChild(el("div", { class: "q-footer-bar" },
      el("button", {
        class: "btn-primary",
        disabled: !state.selectedAnswer.trim(),
        onClick: () => submitActiveQuestion(q)
      }, isMsq && selDisplay ? `Check Official Answer (${selDisplay})` : "Check Official Answer"),
      el("div", { class: "row" },
        el("button", {
          class: "btn-soft btn-sm",
          onClick: () => {
            state.explanationTab = "ai";
            if (!state.explanationCache[q.id] && !state.explanationLoading) requestAiExplanation(q);
            render();
          }
        }, icon("sparkles", "ico-sm"), "Explain with AI"),
        el("button", {
          class: "btn-ghost btn-sm",
          onClick: () => startOrOpenChatSession(q)
        }, icon("chat", "ico-sm"), "Discuss in Chat")
      )
    ));
  } else {
    const ok = isStudentAnswerCorrect(q, state.selectedAnswer);
    card.appendChild(el("div", { class: "result-banner " + (ok ? "correct" : "wrong") },
      el("div", { class: "col-sm" },
        el("strong", {}, ok
          ? `Correct! Verified Official Answer: ${q.officialAnswer}`
          : `Incorrect • Official Verified Answer: ${q.officialAnswer}`),
        el("span", { style: "font-size:12.5px; opacity:0.9;" }, "Attempt synced to your progress history.")
      ),
      el("div", { class: "row" },
        el("button", {
          class: "btn-sm",
          onClick: () => { state.selectedAnswer = ""; state.submitted = false; render(); }
        }, "Try Again"),
        index < total - 1 ? el("button", {
          class: "btn-primary btn-sm",
          onClick: () => { state.activeQuestionIndex = index + 1; resetSolver(); render(); }
        }, "Next PYQ →") : null
      )
    ));
  }

  return card;
}

function submitActiveQuestion(q) {
  const ans = state.selectedAnswer.trim();
  if (!ans) return;
  state.submitted = true;
  const ok = isStudentAnswerCorrect(q, ans);
  recordAttempt(q, ans, ok, "viewer", 30, null);
  render();
}

function renderExplanationTabsCard(q) {
  const aiExp = state.explanationCache[q.id] || null;
  const similar = findSimilarQuestions(q, state.questions, 5);
  const officialSteps = parseSolutionIntoSteps(q.verifiedSolution);

  const tabs = [
    { id: "ai", label: "AI Explanation", ico: "sparkles" },
    { id: "steps", label: "Solution Steps" },
    { id: "concept", label: "Concept Overview" },
    { id: "options", label: "Why Other Options?" },
    { id: "similar", label: `Similar PYQs (${similar.length})` }
  ];

  const body = el("div", { class: "tab-body" });

  if (state.explanationTab === "ai") {
    if (state.explanationLoading) {
      body.appendChild(el("div", { class: "col" },
        el("div", { class: "muted" }, "Generating grounded step-by-step AI explanation..."),
        el("div", { class: "skeleton", style: "height:22px; width:45%;" }),
        el("div", { class: "skeleton", style: "height:64px; width:100%;" }),
        el("div", { class: "skeleton", style: "height:64px; width:90%;" })
      ));
    } else if (state.explanationError) {
      body.appendChild(el("div", { class: "alert-error" }, state.explanationError));
      body.appendChild(el("button", { class: "btn-primary btn-sm", style: "width:fit-content;", onClick: () => requestAiExplanation(q) }, "Retry AI Explanation"));
    } else if (aiExp) {
      body.appendChild(el("div", { class: "between" },
        el("div", { class: "row" },
          el("span", { class: "pill pill-emerald" }, icon("checkCircle", "ico-sm"), `Verified Answer: ${aiExp.answer}`),
          el("h3", {}, "Step-by-Step AI Explanation")
        ),
        el("button", { class: "btn-ghost btn-sm", onClick: () => requestAiExplanation(q) }, "Regenerate")
      ));
      const stepsWrap = el("div", { class: "step-list" });
      (aiExp.solutionSteps.length ? aiExp.solutionSteps : officialSteps).forEach((step, idx) => {
        stepsWrap.appendChild(el("div", { class: "step-row" },
          el("span", { class: "step-num" }, String(idx + 1)),
          mathBlock("step-content", step)
        ));
      });
      body.appendChild(stepsWrap);
      if (aiExp.shortcutMethod) {
        body.appendChild(el("div", { class: "formula-box" },
          el("strong", { style: "display:block; margin-bottom:4px; color:var(--primary);" }, "Exam-Hall Shortcut"),
          mathBlock("", aiExp.shortcutMethod)
        ));
      }
    } else {
      // Prompt to generate AI Explanation while showing verified solution preview if available
      body.appendChild(el("div", { class: "between" },
        el("div", { class: "col-sm" },
          el("h3", {}, "Step-by-Step AI Explanation"),
          el("p", { class: "muted" }, "Generate a structured derivation with KaTeX formulas, exam shortcut, and distractor analysis grounded in the official answer key.")
        ),
        el("button", { class: "btn-primary", onClick: () => requestAiExplanation(q) }, icon("sparkles", "ico-sm"), "Explain with AI")
      ));
      if (officialSteps.length) {
        body.appendChild(el("div", { class: "step-list", style: "padding-top:10px; border-top:1px solid var(--border);" },
          el("span", { class: "pill pill-emerald", style: "width:fit-content;" }, `Official Reference Solution (Answer: ${q.officialAnswer})`),
          ...officialSteps.map((step, i) =>
            el("div", { class: "step-row" },
              el("span", { class: "step-num" }, String(i + 1)),
              mathBlock("step-content", step)
            )
          )
        ));
      }
    }
  } else if (state.explanationTab === "steps") {
    body.appendChild(el("span", { class: "pill pill-emerald", style: "width:fit-content;" }, icon("checkCircle", "ico-sm"), `Official Verified Key: ${q.officialAnswer}`));
    const steps = officialSteps.length ? officialSteps : (aiExp?.solutionSteps || []);
    if (!steps.length) {
      body.appendChild(el("p", { class: "muted" }, "No text solution stored in archive yet. Click Explain with AI to generate numbered steps."));
      body.appendChild(el("button", { class: "btn-primary btn-sm", style: "width:fit-content;", onClick: () => { state.explanationTab = "ai"; requestAiExplanation(q); render(); } }, icon("sparkles", "ico-sm"), "Generate Steps with AI"));
    } else {
      const list = el("div", { class: "step-list" });
      steps.forEach((s, i) => list.appendChild(el("div", { class: "step-row" }, el("span", { class: "step-num" }, String(i + 1)), mathBlock("step-content", s))));
      body.appendChild(list);
    }
  } else if (state.explanationTab === "concept") {
    const formulas = [...new Set([...(q.importantFormulas || []), ...(aiExp?.importantFormulas || [])])];
    const tags = q.conceptTags || [];
    if (aiExp?.conceptExplanation) {
      body.appendChild(el("div", { class: "col-sm" },
        el("h3", {}, "Core Concept Tested"),
        mathBlock("", aiExp.conceptExplanation, "line-height:1.65;")
      ));
    } else {
      body.appendChild(el("div", { class: "between" },
        el("div", { class: "col-sm" },
          el("h3", {}, `${q.subjectName} → ${q.topicName}`),
          el("p", { class: "muted" }, "Generate an AI Concept Overview for deeper intuition and exam-hall traps.")
        ),
        el("button", { class: "btn-soft btn-sm", onClick: () => { state.explanationTab = "concept"; requestAiExplanation(q); } }, icon("sparkles", "ico-sm"), "Analyze Concept")
      ));
    }
    if (formulas.length) {
      body.appendChild(el("div", { class: "col-sm" },
        el("strong", {}, "Key Formulas & Relations"),
        ...formulas.map(f => el("div", { class: "formula-box" }, mathBlock("", f)))
      ));
    }
    if (tags.length) {
      body.appendChild(el("div", { class: "row" }, ...tags.map(t => el("span", { class: "pill pill-blue" }, t))));
    }
  } else if (state.explanationTab === "options") {
    if (aiExp?.incorrectOptionsAnalysis?.length) {
      body.appendChild(el("h3", {}, "Why Other Options Are Incorrect"));
      const list = el("div", { class: "step-list" });
      aiExp.incorrectOptionsAnalysis.forEach((item, idx) => {
        list.appendChild(el("div", { class: "step-row" },
          el("span", { class: "step-num", style: "background:var(--coral-soft); color:var(--coral-on-soft);" }, String(idx + 1)),
          mathBlock("step-content", item)
        ));
      });
      body.appendChild(list);
    } else {
      body.appendChild(el("div", { class: "between" },
        el("div", { class: "col-sm" },
          el("h3", {}, "Distractor & Option Elimination"),
          el("p", { class: "muted" }, "See why each wrong option is a common exam trap.")
        ),
        el("button", { class: "btn-primary btn-sm", onClick: () => requestAiExplanation(q) }, icon("sparkles", "ico-sm"), "Analyze Options with AI")
      ));
    }
  } else {
    if (!similar.length) {
      body.appendChild(el("p", { class: "muted" }, "No conceptually similar PYQs found in the current verified dataset yet."));
    } else {
      similar.forEach(m => {
        body.appendChild(el("div", {
          class: "chapter-row-card",
          style: "cursor:pointer;",
          onClick: () => openQuestionInWorkspace(m.question, similar.map(x => x.question))
        },
          el("div", { class: "between" },
            el("div", { class: "row" },
              el("span", { class: "pill pill-blue" }, `${m.question.examShortName} ${m.question.year}`),
              el("span", { class: "pill" }, m.question.topicName)
            ),
            el("span", { class: "pill pill-emerald tabular" }, `${m.confidencePercent}% match`)
          ),
          mathBlock("", String(m.question.questionText || "").slice(0, 210)),
          el("span", { class: "muted", style: "font-size:12px;" }, m.reason)
        ));
      });
    }
  }

  return el("section", { class: "explanation-card" },
    el("div", { class: "tab-strip", role: "tablist" },
      ...tabs.map(t =>
        el("button", {
          class: "tab-btn" + (state.explanationTab === t.id ? " active" : ""),
          role: "tab",
          onClick: () => { state.explanationTab = t.id; render(); }
        }, t.ico ? icon(t.ico, "ico-sm") : null, t.label)
      )
    ),
    body
  );
}

// ============================================================================
// UI RENDERERS — RIGHT CONTEXTUAL ASSISTANT SIDEBAR
// ============================================================================
function renderRightSidebar(exam) {
  const activeQ = getActiveQuestion();
  const examShort = activeQ?.examShortName || exam?.shortName || "Exam";
  const ansHint = activeQ?.officialAnswer ? `option ${activeQ.officialAnswer}` : "this answer";
  const aiExp = activeQ ? state.explanationCache[activeQ.id] : null;

  const quickPrompts = [
    { ico: "edit", text: "Explain this question step by step" },
    { ico: "checkCircle", text: `Why is ${ansHint} correct?` },
    { ico: "bulb", text: "What concept is used here?" },
    { ico: "book", text: `Give similar ${examShort} PYQs` },
    { ico: "sparkles", text: "Explain in simple words" }
  ];

  const miniLog = state.rightChatMessages.length ? el("div", { class: "mini-chat-log", id: "rightMiniChatLog" },
    ...state.rightChatMessages.map(m => mathBlock(`mini-bubble ${m.role}`, m.content))
  ) : null;

  const chatInput = el("input", {
    type: "text",
    placeholder: "Type your question here...",
    value: state.rightChatInput,
    onInput: e => { state.rightChatInput = e.target.value; },
    onKeydown: e => { if (e.key === "Enter") { e.preventDefault(); sendRightSidebarPrompt(state.rightChatInput); } }
  });

  // Widget 1: Ask PYQora AI
  const askWidget = el("div", { class: "ai-widget-card" },
    el("div", { class: "between" },
      el("div", { class: "ai-widget-head" },
        el("div", { class: "ai-avatar-badge" }, icon("sparkles")),
        el("div", {},
          el("div", { class: "ai-widget-title" }, "Ask PYQora AI"),
          el("div", { class: "ai-widget-sub" }, activeQ ? `Context: ${activeQ.examShortName} ${activeQ.year} • ${activeQ.topicName}` : "Ask doubts, hints, or formulas")
        )
      ),
      state.mobileRightOpen ? el("button", { class: "btn-icon btn-ghost btn-sm", onClick: () => { state.mobileRightOpen = false; render(); } }, icon("close", "ico-sm")) : null
    ),
    !miniLog ? el("div", { class: "quick-prompt-list" },
      ...quickPrompts.map(qp =>
        el("button", {
          class: "quick-prompt-btn",
          disabled: state.rightChatBusy,
          onClick: () => sendRightSidebarPrompt(qp.text)
        }, icon(qp.ico, "ico-sm"), el("span", {}, qp.text))
      )
    ) : miniLog,
    miniLog ? el("div", { class: "between" },
      el("button", { class: "btn-link", style: "font-size:12px;", onClick: () => { state.rightChatMessages = []; render(); } }, "Clear quick chat"),
      el("button", { class: "btn-link", style: "font-size:12px;", onClick: () => startOrOpenChatSession(activeQ) }, "Open Full AI Chat →")
    ) : null,
    el("div", { class: "inline-chat-form" },
      chatInput,
      el("button", {
        class: "btn-primary",
        disabled: state.rightChatBusy,
        title: "Send to PYQora AI",
        onClick: () => sendRightSidebarPrompt(state.rightChatInput)
      }, icon("send", "ico-sm"))
    )
  );

  // Widget 2: Key Concepts & Formulas Card
  const formulas = [...new Set([...(activeQ?.importantFormulas || []), ...(aiExp?.importantFormulas || [])])];
  const tags = activeQ?.conceptTags || [];
  const conceptsWidget = el("div", { class: "ai-widget-card" },
    el("div", { class: "row" },
      el("span", { style: "color:var(--amber);" }, icon("bulb")),
      el("h3", { style: "font-size:15px;" }, "Key Concepts & Formulas")
    )
  );
  if (formulas.length || tags.length) {
    formulas.slice(0, 4).forEach(f => {
      conceptsWidget.appendChild(el("div", { class: "concept-item" },
        el("div", { class: "concept-dot" }, icon("sigma", "ico-sm")),
        mathBlock("", f, "font-size:13px; overflow-x:auto; flex:1;")
      ));
    });
    if (tags.length) {
      conceptsWidget.appendChild(el("div", { class: "row" },
        ...tags.slice(0, 6).map(t => el("span", { class: "pill pill-blue", style: "font-size:11.5px;" }, t))
      ));
    }
  } else if (activeQ) {
    conceptsWidget.appendChild(el("div", { class: "concept-item" },
      el("div", { class: "concept-dot" }, icon("book", "ico-sm")),
      el("div", { class: "col-sm", style: "gap:2px;" },
        el("strong", { style: "font-size:13px;" }, activeQ.topicName),
        el("span", { class: "muted", style: "font-size:12px;" }, `${activeQ.subjectName} • Click "Explain with AI" to auto-extract formulas.`)
      )
    ));
  } else {
    conceptsWidget.appendChild(el("span", { class: "muted" }, "Select any PYQ to inspect its formulas and tested concepts."));
  }

  // Widget 3: Video Explanation Card (when video URL exists in Firestore) OR Quick Study Tools
  const videoUrl = activeQ?.videoUrl || activeQ?.videoExplanationUrl || "";
  const thirdWidget = videoUrl
    ? el("div", { class: "ai-widget-card" },
      el("div", { class: "row" },
        el("span", { style: "color:var(--coral);" }, icon("play")),
        el("div", {},
          el("h3", { style: "font-size:14.5px;" }, "Watch Video Explanation"),
          el("div", { class: "muted", style: "font-size:12px;" }, "Concept explained step by step")
        )
      ),
      el("button", {
        class: "video-thumb-btn",
        onClick: () => { state.modal = "video"; state.modalData = { url: videoUrl, title: `${activeQ.examShortName} ${activeQ.year} — ${activeQ.topicName}` }; render(); }
      },
        el("div", { class: "video-play-circle" }, icon("play")),
        activeQ.videoDuration ? el("span", { class: "video-duration" }, activeQ.videoDuration) : null
      )
    )
    : el("div", { class: "ai-widget-card" },
      el("h3", { style: "font-size:14.5px;" }, "Quick Study Tools"),
      el("div", { class: "quick-prompt-list" },
        el("button", {
          class: "quick-prompt-btn",
          onClick: () => { state.tab = "chat"; state.aiPageMode = "scan"; state.mobileRightOpen = false; render(); }
        }, icon("camera", "ico-sm"), el("span", {}, "Scan Photo PYQ (Vision OCR)")),
        activeQ ? el("button", {
          class: "quick-prompt-btn",
          onClick: () => {
            state.intelTopic = activeQ.topicName;
            state.progressSubTab = "intelligence";
            state.tab = "progress";
            state.mobileRightOpen = false;
            render();
          }
        }, icon("chart", "ico-sm"), el("span", {}, `Topic Trends: ${activeQ.topicName}`)) : null,
        activeQ ? el("button", {
          class: "quick-prompt-btn",
          onClick: () => { openNoteModal(null, activeQ); state.mobileRightOpen = false; }
        }, icon("notes", "ico-sm"), el("span", {}, "Attach Personal Note to PYQ")) : null
      )
    );

  // Optional Question Palette Card when viewing filtered PYQs on Home
  const workspaceList = state.tab === "home" ? getWorkspaceFilteredQuestions() : [];
  const solvedIds = new Set(state.attempts.map(a => a.questionId));
  const paletteWidget = workspaceList.length > 1
    ? el("div", { class: "ai-widget-card" },
      el("div", { class: "between" },
        el("h3", { style: "font-size:14.5px;" }, "Question Palette"),
        el("span", { class: "mono tabular muted", style: "font-size:11.5px;" }, `${state.activeQuestionIndex + 1} / ${workspaceList.length}`)
      ),
      el("div", { class: "q-palette" },
        ...workspaceList.slice(0, 24).map((item, idx) => {
          const isCurr = idx === state.activeQuestionIndex;
          const isSolved = solvedIds.has(item.id);
          return el("button", {
            class: "q-dot-btn" + (isCurr ? " current" : (isSolved ? " answered" : "")),
            title: `Q${idx + 1} • ${item.topicName || ""}`,
            onClick: () => {
              state.activeQuestionIndex = idx;
              resetSolver();
              state.mobileRightOpen = false;
              render();
            }
          }, String(idx + 1));
        })
      ),
      workspaceList.length > 24 ? el("span", { class: "muted", style: "font-size:11.5px;" }, `Showing 1–24 of ${workspaceList.length}. Use pager above for more.`) : null
    )
    : null;

  return el("aside", { class: "right-panel" + (state.mobileRightOpen ? " open" : ""), "aria-label": "Contextual AI Assistant" },
    askWidget,
    paletteWidget,
    conceptsWidget,
    thirdWidget
  );
}

// ============================================================================
// MODALS (GLOBAL CTRL+K SEARCH, EXAM SWITCHER, PROFILE, NOTE, REPORT, CONFIG, PLAN, VIDEO)
// ============================================================================
function openNoteModal(existingNote, linkedQuestion) {
  state.modal = "note";
  state.modalData = {
    noteId: existingNote?.id || null,
    title: existingNote?.title || (linkedQuestion ? `${linkedQuestion.examShortName} ${linkedQuestion.year} — ${linkedQuestion.topicName}` : ""),
    noteText: existingNote?.noteText || "",
    linkedQuestion
  };
  render();
}

function openQuestionInWorkspace(q, contextList = null) {
  state.tab = "home";
  state.modal = null;
  state.mobileLeftOpen = false;
  state.mobileRightOpen = false;
  if (Array.isArray(contextList) && contextList.length) {
    state.customQuestionQueue = contextList;
    state.activeQuestionIndex = Math.max(0, contextList.findIndex(x => x.id === q.id));
  } else {
    state.customQuestionQueue = [q];
    state.activeQuestionIndex = 0;
  }
  resetSolver();
  render();
}

function renderActiveModal(ctx) {
  if (!state.modal) return null;
  const close = () => { state.modal = null; state.modalData = null; render(); };

  let panel = null;

  if (state.modal === "search") {
    const q = state.globalSearchQuery.trim().toLowerCase();
    const exam = getActiveExam();
    const branch = getActiveBranch(exam);
    const scope = getScopedQuestions(exam, branch);
    const hits = q
      ? scope.filter(x => `${x.questionText} ${x.topicName} ${x.subjectName} ${x.year} ${(x.conceptTags || []).join(" ")}`.toLowerCase().includes(q)).slice(0, 20)
      : scope.slice(0, 8);

    const searchIn = el("input", {
      type: "search",
      placeholder: "Type topic, formula, year, or question keyword...",
      value: state.globalSearchQuery,
      onInput: e => { state.globalSearchQuery = e.target.value; render(); }
    });
    requestAnimationFrame(() => searchIn.focus());

    panel = el("div", { class: "modal-panel wide" },
      el("div", { class: "modal-head" },
        el("strong", {}, "Quick PYQ Search (Ctrl + K)"),
        el("button", { class: "btn-icon btn-ghost btn-sm", onClick: close }, icon("close", "ico-sm"))
      ),
      el("div", { class: "modal-body" },
        searchIn,
        hits.length
          ? el("div", { class: "col-sm" }, ...hits.map(item =>
            el("div", {
              class: "chapter-row-card",
              style: "cursor:pointer; padding:11px 13px;",
              onClick: () => openQuestionInWorkspace(item, hits)
            },
              el("div", { class: "row" },
                el("span", { class: "pill pill-blue" }, `${item.examShortName} ${item.year}`),
                el("span", { class: "pill" }, item.subjectName),
                el("span", { class: "pill" }, item.topicName)
              ),
              mathBlock("", String(item.questionText || "").slice(0, 170))
            )
          ))
          : el("p", { class: "muted" }, "No matching PYQs found.")
      )
    );
  } else if (state.modal === "exam") {
    panel = el("div", { class: "modal-panel wide" },
      el("div", { class: "modal-head" },
        el("strong", {}, "Select Target Exam & Sub-Branch"),
        state.profile?.onboardingCompleted
          ? el("button", { class: "btn-icon btn-ghost btn-sm", onClick: close }, icon("close", "ico-sm"))
          : null
      ),
      el("div", { class: "modal-body" },
        renderExamCatalogBrowser(ctx, {
          title: "Choose Your Target Exam",
          subtitle: "Your subjects, chapter progress, and PYQ feed sync automatically between Android and Web.",
          showSkip: true
        })
      )
    );
  } else if (state.modal === "profile") {
    const exam = getActiveExam();
    const branches = exam ? resolvedSubBranches(exam) : [];
    const activeBranch = getActiveBranch(exam);
    const isDark = (document.documentElement.getAttribute("data-theme") || "light") === "dark";
    let nameDraft = state.profile?.fullName || "";
    let dateDraft = state.profile?.targetExamDate || "2027";

    panel = el("div", { class: "modal-panel" },
      el("div", { class: "modal-head" },
        el("strong", {}, "Student Profile & Settings"),
        el("button", { class: "btn-icon btn-ghost btn-sm", onClick: close }, icon("close", "ico-sm"))
      ),
      el("div", { class: "modal-body" },
        el("div", { class: "grid-2" },
          el("div", { class: "col-sm" },
            el("label", { class: "muted" }, "Full Name"),
            el("input", { value: nameDraft, onInput: e => { nameDraft = e.target.value; } })
          ),
          el("div", { class: "col-sm" },
            el("label", { class: "muted" }, "Target Exam Year"),
            el("input", { value: dateDraft, placeholder: "e.g. 2027", onInput: e => { dateDraft = e.target.value; } })
          )
        ),
        el("button", { class: "btn-primary btn-sm", style: "width:fit-content;", onClick: () => saveProfileBasics(nameDraft, dateDraft) }, "Save Profile Details"),

        el("div", { class: "card card-compact col-sm" },
          el("div", { class: "between" },
            el("div", {},
              el("strong", {}, exam ? exam.name : "All Exams Mode"),
              el("div", { class: "muted" }, activeBranch ? `Sub-Branch: ${activeBranch}` : "Exam & Sub-Branch managed here")
            ),
            el("button", { class: "btn-soft btn-sm", onClick: () => { state.modal = "exam"; render(); } }, "Change Exam")
          ),
          branches.length ? el("div", { class: "row", style: "margin-top:6px;" },
            ...branches.map(b =>
              el("button", {
                class: "btn-sm " + (activeBranch === b ? "btn-primary" : ""),
                onClick: () => saveExamSelection(exam, b)
              }, b)
            )
          ) : null
        ),

        el("div", { class: "between", style: "padding:10px 12px; border-radius:10px; border:1px solid var(--border);" },
          el("strong", {}, "Appearance Theme"),
          el("div", { class: "row" },
            el("button", { class: "btn-sm " + (!isDark ? "btn-primary" : ""), onClick: () => { if (isDark) toggleTheme(); } }, icon("sun", "ico-sm"), "Light"),
            el("button", { class: "btn-sm " + (isDark ? "btn-primary" : ""), onClick: () => { if (!isDark) toggleTheme(); } }, icon("moon", "ico-sm"), "Dark")
          )
        ),

        el("div", { class: "between", style: "padding-top:6px;" },
          el("button", { class: "btn-sm", onClick: () => { state.modal = "config"; render(); } }, icon("settings", "ico-sm"), "Firebase Setup"),
          state.guestMode && !state.user
            ? el("button", { class: "btn-primary btn-sm", onClick: () => { close(); exitGuestMode(); } }, icon("user", "ico-sm"), "Sign In to Sync")
            : el("button", { class: "btn-danger-soft btn-sm", onClick: () => { close(); signOut(auth); } }, icon("logout", "ico-sm"), "Sign Out")
        )
      )
    );
  } else if (state.modal === "note") {
    const d = state.modalData || {};
    let title = d.title || "";
    let body = d.noteText || "";
    panel = el("div", { class: "modal-panel" },
      el("div", { class: "modal-head" },
        el("strong", {}, d.noteId ? "Edit Study Note" : "Attach Study Note"),
        el("button", { class: "btn-icon btn-ghost btn-sm", onClick: close }, icon("close", "ico-sm"))
      ),
      el("div", { class: "modal-body" },
        el("input", { placeholder: "Note title", value: title, onInput: e => { title = e.target.value; } }),
        el("textarea", { placeholder: "Write key formulas, shortcuts, or exam traps...", value: body, style: "min-height:150px;", onInput: e => { body = e.target.value; } })
      ),
      el("div", { class: "modal-foot" },
        el("button", { onClick: close }, "Cancel"),
        el("button", { class: "btn-primary", onClick: () => saveStudyNote(d.noteId, title, body, d.linkedQuestion) }, "Save Note")
      )
    );
  } else if (state.modal === "report") {
    const q = state.modalData;
    let reason = "Answer Key Discrepancy";
    let details = "";
    panel = el("div", { class: "modal-panel" },
      el("div", { class: "modal-head" },
        el("strong", {}, "Report Question Issue"),
        el("button", { class: "btn-icon btn-ghost btn-sm", onClick: close }, icon("close", "ico-sm"))
      ),
      el("div", { class: "modal-body" },
        el("select", { onChange: e => { reason = e.target.value; } },
          ...["Answer Key Discrepancy", "Math / Formatting Typo", "Wrong Subject or Chapter", "Duplicate Question", "Other"].map(r =>
            el("option", { value: r, selected: r === reason }, r)
          )
        ),
        el("textarea", { placeholder: "Describe the correction or official answer key reference...", onInput: e => { details = e.target.value; } })
      ),
      el("div", { class: "modal-foot" },
        el("button", { onClick: close }, "Cancel"),
        el("button", { class: "btn-primary", onClick: () => submitQuestionReport(q, reason, details) }, "Submit Report")
      )
    );
  } else if (state.modal === "plan") {
    const quota = getAiQuotaSummary(state.profile, state.isAdmin);
    panel = el("div", { class: "modal-panel" },
      el("div", { class: "modal-head" },
        el("strong", {}, "PYQora Study Plan & AI Quotas"),
        el("button", { class: "btn-icon btn-ghost btn-sm", onClick: close }, icon("close", "ico-sm"))
      ),
      el("div", { class: "modal-body" },
        el("div", { class: "alert-info" },
          quota.unlimited
            ? "Admin Entitlement Active: Unlimited AI explanations, doubt chats, Vision OCR scans, and drills."
            : `Current Plan: ${(state.profile?.planTier || "free").toUpperCase()} • Daily AI Usage: ${quota.used} / ${quota.limit} queries.`
        ),
        el("p", { class: "muted" }, "All verified PYQ archives, practice sessions, bookmarks, notes, and topic trend intelligence are completely free and synced in real time across Android and Web.")
      ),
      el("div", { class: "modal-foot" }, el("button", { class: "btn-primary", onClick: close }, "Got it"))
    );
  } else if (state.modal === "video") {
    const d = state.modalData || {};
    const safeUrl = String(d.url || "").trim();
    const isValidHttp = /^https?:\/\//i.test(safeUrl);
    panel = el("div", { class: "modal-panel wide" },
      el("div", { class: "modal-head" },
        el("strong", {}, d.title || "Video Explanation"),
        el("button", { class: "btn-icon btn-ghost btn-sm", onClick: close }, icon("close", "ico-sm"))
      ),
      el("div", { class: "modal-body" },
        isValidHttp
          ? el("a", { href: safeUrl, target: "_blank", rel: "noopener noreferrer", class: "btn-primary", style: "text-decoration:none; width:fit-content;" }, icon("play", "ico-sm"), "Open Video Explanation ↗")
          : el("p", { class: "muted" }, "Video URL unavailable.")
      )
    );
  } else if (state.modal === "config") {
    const apiKeyIn = el("input", { placeholder: "Firebase Web API Key (AIza...)", value: state.cfg.apiKey || "" });
    const appIdIn = el("input", { placeholder: "Firebase Web App ID", value: state.cfg.appId || "" });
    const snippetIn = el("textarea", { placeholder: "Or paste firebaseConfig = { ... } snippet here" });
    snippetIn.addEventListener("input", () => {
      const parsed = extractConfigFromSnippet(snippetIn.value);
      if (parsed.apiKey) apiKeyIn.value = parsed.apiKey;
      if (parsed.appId) appIdIn.value = parsed.appId;
    });
    panel = el("div", { class: "modal-panel" },
      el("div", { class: "modal-head" },
        el("strong", {}, "Firebase Connection Setup"),
        el("button", { class: "btn-icon btn-ghost btn-sm", onClick: close }, icon("close", "ico-sm"))
      ),
      el("div", { class: "modal-body" },
        el("p", { class: "muted" }, `Project: ${state.cfg.projectId} • Database: ${state.cfg.databaseId}`),
        snippetIn,
        apiKeyIn,
        appIdIn
      ),
      el("div", { class: "modal-foot" },
        el("button", { onClick: close }, "Cancel"),
        el("button", {
          class: "btn-primary",
          onClick: () => {
            state.cfg = saveFirebaseConfig({ apiKey: apiKeyIn.value.trim(), appId: appIdIn.value.trim() });
            location.reload();
          }
        }, "Save & Reconnect")
      )
    );
  }

  return el("div", {
    class: "modal-backdrop",
    onClick: e => { if (e.target === e.currentTarget && !(state.modal === "exam" && !state.profile?.onboardingCompleted)) close(); }
  }, panel);
}

// ============================================================================
// MASTER RENDER LOOP
// ============================================================================
function render() {
  mount.textContent = "";

  const ctx = {
    state,
    el,
    helpers: { getActiveExam, getActiveBranch, getScopedQuestions },
    actions: {
      render,
      resetSolver,
      saveExamSelection,
      toggleBookmark,
      openNoteModal,
      deleteStudyNote,
      openQuestionInWorkspace,
      requestAiExplanation,
      startPracticeSession,
      selectPracticeAnswer,
      finishPracticeSession,
      retryIncorrectPractice,
      exitPracticeSession,
      startOrOpenChatSession,
      selectChatSession,
      sendFullChatMessage,
      runPhotoIdentifyPipeline
    }
  };

  if (!state.user && !state.guestMode) {
    mount.appendChild(renderAuthShell());
    const modal = renderActiveModal(ctx);
    if (modal) mount.appendChild(modal);
    return;
  }

  const exam = getActiveExam();
  const branch = getActiveBranch(exam);
  const scopedQs = getScopedQuestions(exam, branch);

  let centerContent = null;
  if (state.tab === "home") centerContent = renderHomeWorkspace(exam, branch, scopedQs);
  else if (state.tab === "explore") centerContent = renderExploreSection(ctx);
  else if (state.tab === "chat") centerContent = renderAiChatAndScanSection(ctx);
  else if (state.tab === "practice") centerContent = renderPracticeSection(ctx);
  else if (state.tab === "progress") centerContent = renderProgressSection(ctx);
  else if (state.tab === "bookmarks") centerContent = renderBookmarksSection(ctx);
  else if (state.tab === "notes") centerContent = renderNotesSection(ctx);

  // Show contextual right sidebar on Home, Explore, Practice, Progress, Bookmarks, Notes (hide only on full-page AI Chat to maximize chat room)
  const showRightSidebar = state.tab !== "chat";

  const workspace = el("div", { class: "workspace-grid" + (showRightSidebar ? "" : " single-col") },
    el("main", { class: "center-column" }, centerContent),
    showRightSidebar ? renderRightSidebar(exam) : null
  );

  const shell = el("div", { class: "app-shell" },
    renderLeftSidebar(exam, branch, scopedQs),
    el("div", { class: "main-area" },
      renderTopBar(exam, branch),
      workspace
    )
  );

  mount.appendChild(shell);

  // Mobile backdrop & Floating Ask AI trigger
  if (state.mobileLeftOpen || state.mobileRightOpen) {
    mount.appendChild(el("div", {
      class: "drawer-backdrop open",
      onClick: () => { state.mobileLeftOpen = false; state.mobileRightOpen = false; render(); }
    }));
  }
  if (showRightSidebar && !state.mobileRightOpen) {
    mount.appendChild(el("button", {
      class: "btn-primary fab-ai-mobile",
      onClick: () => { state.mobileRightOpen = true; render(); }
    }, icon("sparkles", "ico-sm"), "Ask PYQora AI"));
  }

  const modal = renderActiveModal(ctx);
  if (modal) mount.appendChild(modal);
}

// ============================================================================
// GLOBAL KEYBOARD SHORTCUTS (Ctrl+K Search, Escape Close, Arrow Nav)
// ============================================================================
window.addEventListener("keydown", (e) => {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
    if (!state.user && !state.guestMode) return;
    e.preventDefault();
    state.modal = state.modal === "search" ? null : "search";
    render();
    return;
  }
  if (e.key === "Escape") {
    if (state.modal && !(state.modal === "exam" && !state.profile?.onboardingCompleted)) {
      state.modal = null; state.modalData = null; render();
    } else if (state.showNotifications || state.mobileLeftOpen || state.mobileRightOpen) {
      state.showNotifications = false; state.mobileLeftOpen = false; state.mobileRightOpen = false; render();
    }
    return;
  }
  const tag = (document.activeElement?.tagName || "").toLowerCase();
  if (tag === "input" || tag === "textarea" || tag === "select" || state.modal || state.tab !== "home") return;
  const list = getWorkspaceFilteredQuestions();
  if (e.key === "ArrowRight" && state.activeQuestionIndex < list.length - 1) {
    state.activeQuestionIndex++; resetSolver(); render();
  } else if (e.key === "ArrowLeft" && state.activeQuestionIndex > 0) {
    state.activeQuestionIndex--; resetSolver(); render();
  }
});

// Wait briefly if KaTeX defer script finishes after initial render
window.addEventListener("load", () => {
  if (state.user || state.guestMode) render();
});

initFirebase();
