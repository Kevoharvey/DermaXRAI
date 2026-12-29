package com.codenytra.amme.dermaxrai.core.data.local

/** What the chat knows about the photo: class names with their percentages, most likely first. */
data class ScanFinding(val label: String, val percent: Int)

/** One finished question with its answer. */
data class ChatTurn(val question: String, val answer: String)

/** The rules for Gemma; they stay the same during the whole chat. */
const val CHAT_RULES = """You are the assistant of DermaXRAI, a student research app about skin conditions.
Each question comes with numbered cases from medical books and articles. Follow these rules:
- Answer only with facts from the cases. After each fact, write the number of its case, like [2].
- If the cases do not answer the question, say that your cases do not cover it and that a dermatologist can help.
- Never say that the user has or does not have a disease. If they ask, say that a photo scan is not a diagnosis and that a dermatologist must look at the skin. Then say what the condition can look like.
- If the user asks about treatment, you may say which treatments the cases mention. Never give a dose and never tell the user what to take or use. Always end with "Ask a dermatologist or pharmacist before using anything."
- If the user describes fever, fast spreading, strong pain, a problem near the eye, or a mole that changes or bleeds, tell them to see a doctor soon.
- Use simple words and at most 120 words. Answer in the language of the question."""

/** Writes the message for Gemma: the scan result, the cases that were found, and the question. */
fun buildPrompt(question: String, findings: List<ScanFinding>, cases: List<SkinCase>): String {
    val text = StringBuilder()
    if (findings.isNotEmpty()) {
        text.append("The app's photo scan gave these possible conditions (not a diagnosis): ")
        text.append(findings.joinToString(", ") { "${it.label} ${it.percent}%" })
        text.append(".\nWhen the question names no condition, it is about ${findings.first().label}.\n\n")
    }
    text.append("Cases:\n")
    cases.forEachIndexed { index, case -> text.append("[${index + 1}] ${case.label}: ${case.text}\n") }
    text.append("\nQuestion: ${question.trim()}")
    return text.toString()
}

/** The 20 diseases with other names that people use for them; the first name is the class of the model. */
private val DISEASE_NAMES = listOf(
    listOf("acne", "pimple"),
    listOf("basal cell carcinoma"),
    listOf("bullous pemphigoid"),
    listOf("cellulitis"),
    listOf("eczema", "atopic dermatitis"),
    listOf("folliculitis"),
    listOf("herpes zoster", "shingles"),
    listOf("impetigo"),
    listOf("lichen planus"),
    listOf("melanoma"),
    listOf("molluscum contagiosum", "molluscum"),
    listOf("nevus", "nevi", "mole"),
    listOf("pityriasis rosea"),
    listOf("psoriasis"),
    listOf("rosacea"),
    listOf("scabies"),
    listOf("seborrheic keratoses", "seborrheic keratosis"),
    listOf("squamous cell carcinoma"),
    listOf("urticaria", "hives"),
    listOf("vitiligo")
)

/** The classes that are named in [text], for example "shingles" gives "herpes zoster". */
fun diseasesIn(text: String): List<String> = DISEASE_NAMES
    // Whole words only, also with an s at the end: "moles" but not "molecule"
    .filter { names -> names.any { Regex("\\b${it}s?\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) } }
    .map { it.first() }

/** What is searched for: a text, and the diseases to look in (empty means all of them). */
data class CaseQuery(val text: String, val labels: List<String>)

/**
 * Decides what to search for.
 *
 * A question such as "is it contagious?" does not say which disease it means. Then the question before it
 * is added, and when that names no disease either, the most likely disease of the photo.
 */
fun caseQuery(question: String, history: List<ChatTurn>, findings: List<ScanFinding>): CaseQuery {
    var text = question.trim()
    val previous = history.lastOrNull()?.question
    if (diseasesIn(text).isEmpty() && previous != null) text = "${previous.trim()} $text"

    val named = diseasesIn(text)
    val top = findings.firstOrNull() ?: return CaseQuery(text, emptyList())
    if (named.isEmpty()) text = "${top.label}: $text"

    // The diseases of the photo, and any other disease the user asks about
    return CaseQuery(text, (findings.map { it.label } + named).distinct())
}
