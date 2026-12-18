package com.example.data.model

import androidx.annotation.DrawableRes
import com.example.R

/**
 * Canonical exam categories and branch-specific subject resolver.
 * Keeps category grouping, graphical thumbnails, and branch-specific subjects
 * (e.g., GATE CSE vs ECE vs EEE vs EE vs ME vs CE vs DA) consistent across the entire app.
 */
enum class ExamCategoryGroup(
    val id: String,
    val label: String,
    val shortLabel: String,
    val tagline: String,
    @DrawableRes val thumbnailRes: Int
) {
    ENGINEERING(
        id = "engineering",
        label = "Engineering",
        shortLabel = "Engineering",
        tagline = "JEE Main & Adv, GATE (CSE, ECE, EEE, ME, CE)",
        thumbnailRes = R.drawable.img_cat_engineering
    ),
    MEDICAL(
        id = "medical",
        label = "Medical",
        shortLabel = "Medical",
        tagline = "NEET UG & Pre-Medical PYQ Archives",
        thumbnailRes = R.drawable.img_cat_medical
    ),
    CENTRAL_LEVEL(
        id = "central_level",
        label = "Central Level Exams",
        shortLabel = "Central Level",
        tagline = "UPSC, SSC, Banking, Railway, Defence, CUET, CAT",
        thumbnailRes = R.drawable.img_cat_central
    ),
    STATE_LEVEL(
        id = "state_level",
        label = "State Level Exams",
        shortLabel = "State Level",
        tagline = "State PSC, Police, TET & State Recruitment",
        thumbnailRes = R.drawable.img_cat_state
    ),
    CLASS_11_ENTRANCE(
        id = "class_11_entrance",
        label = "11th Class Entrance",
        shortLabel = "11th Entrance",
        tagline = "AMU, BHU CHS, JMI, Navodaya & Sainik 11th",
        thumbnailRes = R.drawable.img_cat_school_entrance
    ),
    CLASS_9_ENTRANCE(
        id = "class_9_entrance",
        label = "9th Class Entrance",
        shortLabel = "9th Entrance",
        tagline = "JNVST, Sainik School AISSEE, CHS & RMS 9th",
        thumbnailRes = R.drawable.img_cat_school_entrance
    ),
    OTHER(
        id = "other",
        label = "Other Competitive",
        shortLabel = "Other",
        tagline = "CLAT, Olympiads & Custom Imported Exams",
        thumbnailRes = R.drawable.img_cat_central
    )
}

object ExamCatalogHelper {

    val canonicalCategories: List<ExamCategoryGroup> = listOf(
        ExamCategoryGroup.ENGINEERING,
        ExamCategoryGroup.MEDICAL,
        ExamCategoryGroup.CENTRAL_LEVEL,
        ExamCategoryGroup.STATE_LEVEL,
        ExamCategoryGroup.CLASS_11_ENTRANCE,
        ExamCategoryGroup.CLASS_9_ENTRANCE,
        ExamCategoryGroup.OTHER
    )

    val adminCategoryOptions: List<String> = listOf(
        "Engineering",
        "Medical",
        "Central Level Exams",
        "State Level Exams",
        "11th Class Entrance",
        "9th Class Entrance",
        "Other Competitive"
    )

    val defaultGateBranchSubjects: Map<String, List<String>> = mapOf(
        "CSE" to listOf(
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
        ),
        "ECE" to listOf(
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
        ),
        "EEE" to listOf(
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
        ),
        "EE" to listOf(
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
        ),
        "ME" to listOf(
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
        ),
        "CE" to listOf(
            "Engineering Mathematics",
            "Structural Engineering",
            "Geotechnical Engineering",
            "Water Resources Engineering",
            "Environmental Engineering",
            "Transportation Engineering",
            "Geomatics Engineering",
            "General Aptitude",
            "BEU"
        ),
        "DA" to listOf(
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
        )
    )

    val defaultClass11BranchSubjects: Map<String, List<String>> = mapOf(
        "Science (PCM/PCB)" to listOf("Physics", "Chemistry", "Mathematics", "Biology", "English", "General Knowledge"),
        "Commerce" to listOf("Mathematics", "Economics & Commerce", "Social Studies", "English", "General Knowledge"),
        "Arts / Humanities" to listOf("History", "Geography", "Civics & Polity", "English", "General Knowledge")
    )

    fun categoryGroupFor(exam: Exam): ExamCategoryGroup {
        val cat = exam.category.trim().lowercase()
        val id = exam.id.trim().lowercase()
        val name = exam.name.trim().lowercase()

        return when {
            "11th" in cat || "class 11" in cat || "11th" in id || "11th" in name || "class 11" in name ->
                ExamCategoryGroup.CLASS_11_ENTRANCE
            "9th" in cat || "class 9" in cat || "9th" in id || "9th" in name || "class 9" in name ->
                ExamCategoryGroup.CLASS_9_ENTRANCE
            "engineer" in cat || id.startsWith("jee") || id.startsWith("gate") ->
                ExamCategoryGroup.ENGINEERING
            "medical" in cat || id.startsWith("neet") ->
                ExamCategoryGroup.MEDICAL
            "state" in cat || "police" in cat || "law enforcement" in cat || id.startsWith("state_") || id.startsWith("police") || "uppsc" in name || "bpsc" in name ->
                ExamCategoryGroup.STATE_LEVEL
            "central" in cat || "civil" in cat || "govt" in cat || "government" in cat ||
                "bank" in cat || "rail" in cat || "defence" in cat || "defense" in cat ||
                "university" in cat || "management" in cat || "lectureship" in cat ||
                id in setOf("upsc_cse", "ssc_cgl", "banking_ibps", "railway_rrb", "cat_mba", "cuet_ug", "ugc_net", "defence_exams") ->
                ExamCategoryGroup.CENTRAL_LEVEL
            else -> ExamCategoryGroup.OTHER
        }
    }

    @DrawableRes
    fun thumbnailFor(exam: Exam): Int = categoryGroupFor(exam).thumbnailRes

    fun normalizeSubBranch(branch: String?): String {
        val clean = cleanLabel(branch.orEmpty())
        if (clean.isEmpty()) return ""
        return if (clean.equals("CSC", ignoreCase = true)) "CSE" else clean
    }

    fun defaultSubjectsForBranch(exam: Exam, branch: String): List<String> {
        val cleanBranch = normalizeSubBranch(branch)
        if (cleanBranch.isEmpty()) return exam.subjects
        val idLower = exam.id.lowercase()
        val shortLower = exam.shortName.lowercase()

        if (idLower.startsWith("gate") || shortLower == "gate") {
            defaultGateBranchSubjects.entries
                .firstOrNull { it.key.equals(cleanBranch, ignoreCase = true) }
                ?.let { return it.value }
        }
        if (idLower.contains("11")) {
            defaultClass11BranchSubjects.entries
                .firstOrNull { it.key.equals(cleanBranch, ignoreCase = true) }
                ?.let { return it.value }
        }
        return exam.subjects
    }

    private val whitespaceRegex = Regex("\\s+")
    private val punctStripRegex = Regex("[,.:;()\\-_/]+")

    private val subjectAliasCanonical = mapOf(
        "dbms" to "dbms",
        "database management" to "dbms",
        "database management system" to "dbms",
        "database management systems" to "dbms",
        "databases" to "dbms",
        "os" to "operating system",
        "operating system" to "operating system",
        "operating systems" to "operating system",
        "cn" to "computer network",
        "computer network" to "computer network",
        "computer networks" to "computer network",
        "coa" to "computer organization",
        "co" to "computer organization",
        "computer organization" to "computer organization",
        "computer organisation" to "computer organization",
        "computer architecture" to "computer organization",
        "computer organization and architecture" to "computer organization",
        "computer organisation and architecture" to "computer organization",
        "toc" to "theory of computation",
        "theory of computation" to "theory of computation",
        "automata" to "theory of computation",
        "automata theory" to "theory of computation",
        "cd" to "compiler design",
        "compiler design" to "compiler design",
        "compilers" to "compiler design",
        "ds" to "data structure",
        "data structure" to "data structure",
        "data structures" to "data structure",
        "algo" to "algorithm",
        "algorithm" to "algorithm",
        "algorithms" to "algorithm",
        "dl" to "digital logic",
        "dld" to "digital logic",
        "digital logic" to "digital logic",
        "digital logic design" to "digital logic",
        "em" to "engineering mathematics",
        "eng math" to "engineering mathematics",
        "engg math" to "engineering mathematics",
        "engineering math" to "engineering mathematics",
        "engineering mathematics" to "engineering mathematics",
        "ga" to "general aptitude",
        "aptitude" to "general aptitude",
        "general aptitude" to "general aptitude",
        "gk" to "general knowledge",
        "general knowledge" to "general knowledge",
        "gs" to "general studies",
        "general study" to "general studies",
        "general studies" to "general studies",
        "maths" to "mathematics",
        "math" to "mathematics",
        "mathematics" to "mathematics"
    )

    fun cleanLabel(raw: String): String =
        raw.trim().replace(whitespaceRegex, " ")

    fun sanitizeFirestoreMapKey(raw: String): String =
        cleanLabel(raw)
            .replace(".", "")
            .replace("/", "-")
            .replace("[", "(")
            .replace("]", ")")
            .replace("~", "-")
            .replace("*", "")
            .take(100)
            .ifBlank { "General" }

    private fun singularizeWord(word: String): String {
        if (word.length <= 4) return word
        if (word.endsWith("ics") || word.endsWith("ss") || word.endsWith("us") || word.endsWith("is")) {
            return word
        }
        return if (word.endsWith("ies") && word.length > 5) {
            word.dropLast(3) + "y"
        } else if (word.endsWith("s")) {
            word.dropLast(1)
        } else {
            word
        }
    }

    /**
     * Produces a canonical deduplication key so variations like
     * "Operating System" vs "Operating Systems", "Signals & Systems" vs "Signals and Systems",
     * "DBMS" vs "Database Management Systems", or extra spaces/case never create duplicate subjects.
     */
    fun canonicalSubjectKey(raw: String): String {
        val cleaned = cleanLabel(raw)
            .lowercase()
            .replace("&", " and ")
            .replace(punctStripRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()
        if (cleaned.isEmpty()) return ""
        subjectAliasCanonical[cleaned]?.let { return it }
        val normalizedWords = cleaned.split(" ").joinToString(" ") { singularizeWord(it) }
        return subjectAliasCanonical[normalizedWords] ?: normalizedWords
    }

    fun canonicalChapterKey(raw: String): String {
        val cleaned = cleanLabel(raw)
            .lowercase()
            .replace("&", " and ")
            .replace(punctStripRegex, " ")
            .replace(whitespaceRegex, " ")
            .trim()
        return cleaned
    }

    fun subjectsMatch(a: String?, b: String?): Boolean {
        val ka = canonicalSubjectKey(a.orEmpty())
        val kb = canonicalSubjectKey(b.orEmpty())
        return ka.isNotEmpty() && ka == kb
    }

    fun chaptersMatch(a: String?, b: String?): Boolean {
        val ka = canonicalChapterKey(a.orEmpty())
        val kb = canonicalChapterKey(b.orEmpty())
        return ka.isNotEmpty() && ka == kb
    }

    fun deduplicateSubjects(items: Iterable<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (raw in items) {
            val clean = cleanLabel(raw)
            if (clean.isEmpty()) continue
            val key = canonicalSubjectKey(clean)
            if (key.isNotEmpty() && seen.add(key)) {
                result.add(clean)
            }
        }
        return result
    }

    fun deduplicateChapters(items: Iterable<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (raw in items) {
            val clean = cleanLabel(raw)
            if (clean.isEmpty()) continue
            val key = canonicalChapterKey(clean)
            if (key.isNotEmpty() && seen.add(key)) {
                result.add(clean)
            }
        }
        return result
    }

    fun resolveCanonicalSubjectName(raw: String, knownSubjects: List<String>): String {
        val clean = cleanLabel(raw)
        if (clean.isEmpty()) return knownSubjects.firstOrNull() ?: "General"
        val match = knownSubjects.firstOrNull { subjectsMatch(it, clean) }
        return match ?: clean
    }

    /**
     * Resolves the authoritative, strictly deduplicated subject list for an Exam + optional Sub-Branch.
     * Priority:
     * 1. Admin-configured `branchSubjects[subBranch]` stored in Firestore
     * 2. Built-in branch defaults (e.g., GATE CSE vs ECE vs EEE vs EE vs ME vs CE vs DA)
     * 3. Exam's base `subjects` list
     */
    fun resolvedSubjects(exam: Exam?, subBranch: String?): List<String> {
        if (exam == null) return emptyList()
        val cleanBranch = normalizeSubBranch(subBranch).takeIf { it.isNotEmpty() }
        val idLower = exam.id.lowercase()
        val shortLower = exam.shortName.lowercase()
        val isGate = idLower == "gate_cse" || idLower.startsWith("gate") || shortLower == "gate"

        var base: List<String> = emptyList()
        if (cleanBranch != null) {
            val fromFirestore = exam.branchSubjects.entries
                .firstOrNull { normalizeSubBranch(it.key).equals(cleanBranch, ignoreCase = true) }
                ?.value
                ?.let { deduplicateSubjects(it) }
            if (!fromFirestore.isNullOrEmpty()) {
                base = fromFirestore
            } else {
                val builtIn = deduplicateSubjects(defaultSubjectsForBranch(exam, cleanBranch))
                if (builtIn.isNotEmpty()) base = builtIn
            }
        }
        if (base.isEmpty()) {
            base = deduplicateSubjects(exam.subjects)
        }
        return if (isGate && base.none { subjectsMatch(it, "BEU") }) {
            base + "BEU"
        } else {
            base
        }
    }

    /**
     * Returns only the Admin-configured chapters saved on the Exam document for a given subject.
     */
    fun configuredChaptersForSubject(exam: Exam?, subjectName: String): List<String> {
        if (exam == null || subjectName.isBlank()) return emptyList()
        val matchingLists = exam.subjectChapters.entries
            .filter { subjectsMatch(it.key, subjectName) }
            .flatMap { it.value }
        return deduplicateChapters(matchingLists)
    }

    /**
     * Returns all deduplicated chapters for an exam + subject (combining Admin-configured chapters
     * and topic names present in questions).
     */
    fun resolvedChapters(
        exam: Exam?,
        subjectName: String?,
        examQuestions: List<Question>
    ): List<String> {
        val configured = if (exam == null) {
            emptyList()
        } else if (subjectName.isNullOrBlank()) {
            exam.subjectChapters.values.flatten()
        } else {
            configuredChaptersForSubject(exam, subjectName)
        }
        val fromQuestions = examQuestions
            .filter { q -> subjectName.isNullOrBlank() || subjectsMatch(q.subjectName, subjectName) }
            .map { it.topicName }
        return deduplicateChapters(configured + fromQuestions)
    }

    /**
     * Resolves sub-branches for an exam, gracefully upgrading legacy GATE Firestore docs
     * so EEE is immediately available alongside CSE, ECE, EE, ME, CE, DA.
     */
    fun resolvedSubBranches(exam: Exam?): List<String> {
        if (exam == null) return emptyList()
        val seen = LinkedHashSet<String>()
        val base = exam.subBranches.mapNotNull { raw ->
            val clean = normalizeSubBranch(raw)
            if (clean.isNotEmpty() && seen.add(clean.lowercase())) clean else null
        }
        if ((exam.id.equals("gate_cse", ignoreCase = true) || exam.shortName.equals("GATE", ignoreCase = true)) &&
            base.isNotEmpty() &&
            base.none { it.equals("EEE", ignoreCase = true) } &&
            base.any { it.equals("EE", ignoreCase = true) }
        ) {
            val mutable = base.toMutableList()
            val eeIdx = mutable.indexOfFirst { it.equals("EE", ignoreCase = true) }
            if (eeIdx >= 0) mutable.add(eeIdx, "EEE") else mutable.add("EEE")
            return mutable
        }
        return base
    }

    fun matchesExamAndBranch(question: Question, examId: String?, subBranch: String?): Boolean {
        val matchExam = examId.isNullOrBlank() || question.examId == examId
        if (!matchExam) return false
        val normalizedSelected = normalizeSubBranch(subBranch)
        if (normalizedSelected.isEmpty()) return true
        // When a sub-branch is chosen, match questions explicitly tagged for that branch
        // OR untagged/common questions (e.g., General Aptitude / Engineering Mathematics)
        val normalizedQuestionBranch = normalizeSubBranch(question.subBranch)
        return normalizedQuestionBranch.isEmpty() ||
            normalizedQuestionBranch.equals(normalizedSelected, ignoreCase = true)
    }

    private val rawHtmlRegex = Regex("<\\s*/?\\s*(div|span|br|p|table|tr|td|img|script|style)[^>]*>|&nbsp;|&amp;|&lt;|&gt;", RegexOption.IGNORE_CASE)
    private val inlineOptionsInStemRegex = Regex("\\([A-Da-d]\\).+\\([B-Db-d]\\)")
    private val emptyOptionTextRegex = Regex("^\\(?[A-Da-d]\\)?[).:\\-\\s]*$")

    /**
     * Detects common formatting issues in imported PYQs so admins can quickly filter
     * and bulk-delete broken questions. Returns a short reason string or null if clean.
     */
    fun formatIssueReason(q: Question): String? {
        val text = q.questionText.trim()
        if (text.length < 15) return "Question text too short"
        if (text.contains('\uFFFD')) return "Corrupted characters"
        if (rawHtmlRegex.containsMatchIn(text)) return "Raw HTML tags in text"
        if (text.equals("null", ignoreCase = true) || text.equals("undefined", ignoreCase = true)) {
            return "Invalid placeholder text"
        }
        if ((q.questionType == "MCQ" || q.questionType == "MSQ") && q.options.size < 2) {
            return "Missing MCQ options"
        }
        if (q.options.any { it.isBlank() || emptyOptionTextRegex.matches(it.trim()) }) {
            return "Empty option value"
        }
        if (q.options.isEmpty() && inlineOptionsInStemRegex.containsMatchIn(text)) {
            return "Options merged into stem"
        }
        val ans = q.officialAnswer.trim()
        if (ans.isEmpty() || ans == "?" || ans.equals("n/a", ignoreCase = true) || ans.equals("null", ignoreCase = true)) {
            return "Missing official answer"
        }
        if (q.subjectName.isBlank() || q.topicName.isBlank()) {
            return "Missing subject/chapter"
        }
        return null
    }
}
