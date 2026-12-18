// Shared exam categories, graphical thumbnails, and branch-specific subject resolver
// Kept in sync with Android's ExamCatalogHelper.kt

export const EXAM_CATEGORIES = [
  {
    id: "engineering",
    label: "Engineering",
    shortLabel: "Engineering",
    tagline: "JEE Main & Adv, GATE (CSE, ECE, EEE, ME, CE)",
    thumb: "../assets/img_cat_engineering.jpg"
  },
  {
    id: "medical",
    label: "Medical",
    shortLabel: "Medical",
    tagline: "NEET UG & Pre-Medical PYQ Archives",
    thumb: "../assets/img_cat_medical.jpg"
  },
  {
    id: "central_level",
    label: "Central Level Exams",
    shortLabel: "Central Level",
    tagline: "UPSC, SSC, Banking, Railway, Defence, CUET, CAT",
    thumb: "../assets/img_cat_central.jpg"
  },
  {
    id: "state_level",
    label: "State Level Exams",
    shortLabel: "State Level",
    tagline: "State PSC, Police, TET & State Recruitment",
    thumb: "../assets/img_cat_state.jpg"
  },
  {
    id: "class_11_entrance",
    label: "11th Class Entrance",
    shortLabel: "11th Entrance",
    tagline: "AMU, BHU CHS, JMI, Navodaya & Sainik 11th",
    thumb: "../assets/img_cat_school_entrance.jpg"
  },
  {
    id: "class_9_entrance",
    label: "9th Class Entrance",
    shortLabel: "9th Entrance",
    tagline: "JNVST, Sainik School AISSEE, CHS & RMS 9th",
    thumb: "../assets/img_cat_school_entrance.jpg"
  },
  {
    id: "other",
    label: "Other Competitive",
    shortLabel: "Other",
    tagline: "CLAT, Olympiads & Custom Imported Exams",
    thumb: "../assets/img_cat_central.jpg"
  }
];

export const ADMIN_CATEGORY_OPTIONS = [
  "Engineering",
  "Medical",
  "Central Level Exams",
  "State Level Exams",
  "11th Class Entrance",
  "9th Class Entrance",
  "Other Competitive"
];

export const DEFAULT_GATE_BRANCH_SUBJECTS = {
  CSE: [
    "Engineering Mathematics",
    "Discrete Mathematics",
    "Data Structures",
    "Algorithms",
    "Operating Systems",
    "DBMS",
    "Computer Networks",
    "Computer Organization",
    "Theory of Computation",
    "Compiler Design",
    "Digital Logic",
    "General Aptitude",
    "BEU"
  ],
  ECE: [
    "Engineering Mathematics",
    "Networks, Signals & Systems",
    "Electronic Devices",
    "Analog Circuits",
    "Digital Circuits",
    "Control Systems",
    "Communications",
    "Electromagnetics",
    "General Aptitude",
    "BEU"
  ],
  EEE: [
    "Engineering Mathematics",
    "Electric Circuits",
    "Electromagnetic Fields",
    "Signals & Systems",
    "Electrical Machines",
    "Power Systems",
    "Control Systems",
    "Power Electronics",
    "Analog & Digital Electronics",
    "Electrical Measurements",
    "General Aptitude",
    "BEU"
  ],
  EE: [
    "Engineering Mathematics",
    "Electric Circuits",
    "Electromagnetic Fields",
    "Signals & Systems",
    "Electrical Machines",
    "Power Systems",
    "Control Systems",
    "Power Electronics",
    "Analog & Digital Electronics",
    "Electrical Measurements",
    "General Aptitude",
    "BEU"
  ],
  ME: [
    "Engineering Mathematics",
    "Engineering Mechanics",
    "Strength of Materials",
    "Theory of Machines",
    "Fluid Mechanics",
    "Thermodynamics",
    "Heat Transfer",
    "Manufacturing Engineering",
    "Industrial Engineering",
    "General Aptitude",
    "BEU"
  ],
  CE: [
    "Engineering Mathematics",
    "Structural Engineering",
    "Geotechnical Engineering",
    "Water Resources Engineering",
    "Environmental Engineering",
    "Transportation Engineering",
    "Geomatics Engineering",
    "General Aptitude",
    "BEU"
  ],
  DA: [
    "Probability & Statistics",
    "Linear Algebra",
    "Calculus & Optimization",
    "Programming & Data Structures",
    "Algorithms",
    "Database Management",
    "Machine Learning",
    "Artificial Intelligence",
    "General Aptitude",
    "BEU"
  ]
};

export const DEFAULT_CLASS11_BRANCH_SUBJECTS = {
  "Science (PCM/PCB)": ["Physics", "Chemistry", "Mathematics", "Biology", "English", "General Knowledge"],
  Commerce: ["Mathematics", "Economics & Commerce", "Social Studies", "English", "General Knowledge"],
  "Arts / Humanities": ["History", "Geography", "Civics & Polity", "English", "General Knowledge"]
};

export function categoryGroupFor(exam) {
  if (!exam) return EXAM_CATEGORIES[6];
  const cat = String(exam.category || "").trim().toLowerCase();
  const id = String(exam.id || "").trim().toLowerCase();
  const name = String(exam.name || "").trim().toLowerCase();

  if (cat.includes("11th") || cat.includes("class 11") || id.includes("11th") || name.includes("11th") || name.includes("class 11")) {
    return EXAM_CATEGORIES[4];
  }
  if (cat.includes("9th") || cat.includes("class 9") || id.includes("9th") || name.includes("9th") || name.includes("class 9")) {
    return EXAM_CATEGORIES[5];
  }
  if (cat.includes("engineer") || id.startsWith("jee") || id.startsWith("gate")) {
    return EXAM_CATEGORIES[0];
  }
  if (cat.includes("medical") || id.startsWith("neet")) {
    return EXAM_CATEGORIES[1];
  }
  if (cat.includes("state") || cat.includes("police") || cat.includes("law enforcement") || id.startsWith("state_") || id.startsWith("police") || name.includes("uppsc") || name.includes("bpsc")) {
    return EXAM_CATEGORIES[3];
  }
  if (
    cat.includes("central") || cat.includes("civil") || cat.includes("govt") || cat.includes("government") ||
    cat.includes("bank") || cat.includes("rail") || cat.includes("defence") || cat.includes("defense") ||
    cat.includes("university") || cat.includes("management") || cat.includes("lectureship") ||
    ["upsc_cse", "ssc_cgl", "banking_ibps", "railway_rrb", "cat_mba", "cuet_ug", "ugc_net", "defence_exams"].includes(id)
  ) {
    return EXAM_CATEGORIES[2];
  }
  return EXAM_CATEGORIES[6];
}

const SUBJECT_ALIAS_CANONICAL = {
  dbms: "dbms",
  "database management": "dbms",
  "database management system": "dbms",
  "database management systems": "dbms",
  databases: "dbms",
  os: "operating system",
  "operating system": "operating system",
  "operating systems": "operating system",
  cn: "computer network",
  "computer network": "computer network",
  "computer networks": "computer network",
  coa: "computer organization",
  co: "computer organization",
  "computer organization": "computer organization",
  "computer organisation": "computer organization",
  "computer architecture": "computer organization",
  "computer organization and architecture": "computer organization",
  "computer organisation and architecture": "computer organization",
  toc: "theory of computation",
  "theory of computation": "theory of computation",
  automata: "theory of computation",
  "automata theory": "theory of computation",
  cd: "compiler design",
  "compiler design": "compiler design",
  compilers: "compiler design",
  ds: "data structure",
  "data structure": "data structure",
  "data structures": "data structure",
  algo: "algorithm",
  algorithm: "algorithm",
  algorithms: "algorithm",
  dl: "digital logic",
  dld: "digital logic",
  "digital logic": "digital logic",
  "digital logic design": "digital logic",
  em: "engineering mathematics",
  "eng math": "engineering mathematics",
  "engg math": "engineering mathematics",
  "engineering math": "engineering mathematics",
  "engineering mathematics": "engineering mathematics",
  ga: "general aptitude",
  aptitude: "general aptitude",
  "general aptitude": "general aptitude",
  gk: "general knowledge",
  "general knowledge": "general knowledge",
  gs: "general studies",
  "general study": "general studies",
  "general studies": "general studies",
  maths: "mathematics",
  math: "mathematics",
  mathematics: "mathematics"
};

export function cleanLabel(raw) {
  return String(raw || "").trim().replace(/\s+/g, " ");
}

export function sanitizeFirestoreMapKey(raw) {
  return cleanLabel(raw)
    .replace(/\./g, "")
    .replace(/\//g, "-")
    .replace(/\[/g, "(")
    .replace(/\]/g, ")")
    .replace(/~/g, "-")
    .replace(/\*/g, "")
    .slice(0, 100) || "General";
}

function singularizeWord(w) {
  if (w.length <= 4) return w;
  if (w.endsWith("ics") || w.endsWith("ss") || w.endsWith("us") || w.endsWith("is")) return w;
  if (w.endsWith("ies") && w.length > 5) return w.slice(0, -3) + "y";
  if (w.endsWith("s")) return w.slice(0, -1);
  return w;
}

export function canonicalSubjectKey(raw) {
  const cleaned = cleanLabel(raw)
    .toLowerCase()
    .replace(/&/g, " and ")
    .replace(/[,.:;()\-_/]+/g, " ")
    .replace(/\s+/g, " ")
    .trim();
  if (!cleaned) return "";
  if (SUBJECT_ALIAS_CANONICAL[cleaned]) return SUBJECT_ALIAS_CANONICAL[cleaned];
  const normalizedWords = cleaned.split(" ").map(singularizeWord).join(" ");
  return SUBJECT_ALIAS_CANONICAL[normalizedWords] || normalizedWords;
}

export function canonicalChapterKey(raw) {
  return cleanLabel(raw)
    .toLowerCase()
    .replace(/&/g, " and ")
    .replace(/[,.:;()\-_/]+/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

export function subjectsMatch(a, b) {
  const ka = canonicalSubjectKey(a);
  const kb = canonicalSubjectKey(b);
  return Boolean(ka) && ka === kb;
}

export function chaptersMatch(a, b) {
  const ka = canonicalChapterKey(a);
  const kb = canonicalChapterKey(b);
  return Boolean(ka) && ka === kb;
}

export function deduplicateSubjects(items) {
  const seen = new Set();
  const out = [];
  for (const raw of (items || [])) {
    const clean = cleanLabel(raw);
    if (!clean) continue;
    const key = canonicalSubjectKey(clean);
    if (key && !seen.has(key)) {
      seen.add(key);
      out.push(clean);
    }
  }
  return out;
}

export function deduplicateChapters(items) {
  const seen = new Set();
  const out = [];
  for (const raw of (items || [])) {
    const clean = cleanLabel(raw);
    if (!clean) continue;
    const key = canonicalChapterKey(clean);
    if (key && !seen.has(key)) {
      seen.add(key);
      out.push(clean);
    }
  }
  return out;
}

export function resolveCanonicalSubjectName(raw, knownSubjects) {
  const clean = cleanLabel(raw);
  if (!clean) return (knownSubjects && knownSubjects[0]) || "General";
  const found = (knownSubjects || []).find(s => subjectsMatch(s, clean));
  return found || clean;
}

export function normalizeSubBranch(raw) {
  const clean = cleanLabel(raw);
  if (!clean) return "";
  return clean.toLowerCase() === "csc" ? "CSE" : clean;
}

export function resolvedSubBranches(exam) {
  if (!exam || !Array.isArray(exam.subBranches)) return [];
  const seen = new Set();
  const base = [];
  for (const raw of exam.subBranches) {
    const clean = normalizeSubBranch(raw);
    if (clean && !seen.has(clean.toLowerCase())) {
      seen.add(clean.toLowerCase());
      base.push(clean);
    }
  }
  const idLower = String(exam.id || "").toLowerCase();
  const shortLower = String(exam.shortName || "").toLowerCase();
  if (
    (idLower === "gate_cse" || shortLower === "gate") &&
    base.length > 0 &&
    !base.some(b => b.toLowerCase() === "eee") &&
    base.some(b => b.toLowerCase() === "ee")
  ) {
    const eeIdx = base.findIndex(b => b.toLowerCase() === "ee");
    const copy = [...base];
    copy.splice(eeIdx >= 0 ? eeIdx : copy.length, 0, "EEE");
    return copy;
  }
  return base;
}

export function defaultSubjectsForBranch(exam, branch) {
  const clean = normalizeSubBranch(branch);
  if (!clean) return Array.isArray(exam?.subjects) ? exam.subjects : [];
  const idLower = String(exam?.id || "").toLowerCase();
  const shortLower = String(exam?.shortName || "").toLowerCase();

  if (idLower.startsWith("gate") || shortLower === "gate") {
    const key = Object.keys(DEFAULT_GATE_BRANCH_SUBJECTS).find(k => k.toLowerCase() === clean.toLowerCase());
    if (key) return DEFAULT_GATE_BRANCH_SUBJECTS[key];
  }
  if (idLower.includes("11")) {
    const key = Object.keys(DEFAULT_CLASS11_BRANCH_SUBJECTS).find(k => k.toLowerCase() === clean.toLowerCase());
    if (key) return DEFAULT_CLASS11_BRANCH_SUBJECTS[key];
  }
  return Array.isArray(exam?.subjects) ? exam.subjects : [];
}

export function resolvedSubjects(exam, subBranch) {
  if (!exam) return [];
  const clean = normalizeSubBranch(subBranch);
  const idLower = String(exam.id || "").toLowerCase();
  const shortLower = String(exam.shortName || "").toLowerCase();
  const isGate = idLower === "gate_cse" || idLower.startsWith("gate") || shortLower === "gate";
  let list = [];
  if (clean) {
    if (exam.branchSubjects && typeof exam.branchSubjects === "object") {
      const matchKey = Object.keys(exam.branchSubjects).find(k => normalizeSubBranch(k).toLowerCase() === clean.toLowerCase());
      if (matchKey && Array.isArray(exam.branchSubjects[matchKey]) && exam.branchSubjects[matchKey].length > 0) {
        list = deduplicateSubjects(exam.branchSubjects[matchKey]);
      }
    }
    if (list.length === 0) {
      const builtIn = deduplicateSubjects(defaultSubjectsForBranch(exam, clean));
      if (builtIn.length > 0) list = builtIn;
    }
  }
  if (list.length === 0) {
    list = deduplicateSubjects(exam.subjects || []);
  }
  if (isGate && !list.some(s => subjectsMatch(s, "BEU"))) {
    list = [...list, "BEU"];
  }
  return list;
}

export function configuredChaptersForSubject(exam, subjectName) {
  if (!exam || !subjectName || !exam.subjectChapters || typeof exam.subjectChapters !== "object") return [];
  const collected = [];
  for (const [k, v] of Object.entries(exam.subjectChapters)) {
    if (subjectsMatch(k, subjectName) && Array.isArray(v)) {
      collected.push(...v);
    }
  }
  return deduplicateChapters(collected);
}

export function resolvedChapters(exam, subjectName, examQuestions = []) {
  let configured = [];
  if (exam && exam.subjectChapters && typeof exam.subjectChapters === "object") {
    if (!subjectName) {
      for (const v of Object.values(exam.subjectChapters)) {
        if (Array.isArray(v)) configured.push(...v);
      }
    } else {
      configured = configuredChaptersForSubject(exam, subjectName);
    }
  }
  const fromQs = (examQuestions || [])
    .filter(q => !subjectName || subjectsMatch(q.subjectName, subjectName))
    .map(q => q.topicName);
  return deduplicateChapters([...configured, ...fromQs]);
}

export function formatIssueReason(q) {
  const text = String(q?.questionText || "").trim();
  if (text.length < 15) return "Question text too short";
  if (text.includes("\uFFFD")) return "Corrupted characters";
  if (/<\s*\/?\s*(div|span|br|p|table|tr|td|img|script|style)[^>]*>|&nbsp;|&amp;|&lt;|&gt;/i.test(text)) {
    return "Raw HTML tags in text";
  }
  if (/^(null|undefined)$/i.test(text)) return "Invalid placeholder text";
  const opts = Array.isArray(q?.options) ? q.options : [];
  const qType = q?.questionType || "MCQ";
  if ((qType === "MCQ" || qType === "MSQ") && opts.length < 2) return "Missing MCQ options";
  if (opts.some(o => !String(o || "").trim() || /^\(?[A-Da-d]\)?[).:\-\s]*$/.test(String(o || "").trim()))) {
    return "Empty option value";
  }
  if (opts.length === 0 && /\([A-Da-d]\).+\([B-Db-d]\)/.test(text)) return "Options merged into stem";
  const ans = String(q?.officialAnswer || "").trim();
  if (!ans || ans === "?" || /^(n\/a|null|undefined)$/i.test(ans)) return "Missing official answer";
  if (!String(q?.subjectName || "").trim() || !String(q?.topicName || "").trim()) return "Missing subject/chapter";
  return null;
}
