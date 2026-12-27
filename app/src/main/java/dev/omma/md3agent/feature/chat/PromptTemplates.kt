package dev.omma.md3agent.feature.chat

/** Placeholder inside a prompt template that the current draft replaces. */
const val PROMPT_TEMPLATE_PLACEHOLDER = "{text}"

/**
 * Applies a quick-action [template] to the current [draft]:
 * - a template containing {text} gets the draft substituted in;
 * - with an empty draft the template becomes the draft;
 * - otherwise the template is prepended above the draft, so nothing the
 *   user already typed is lost.
 */
fun applyPromptTemplate(template: String, draft: String): String {
    val cleanTemplate = template.trim()
    if (cleanTemplate.isEmpty()) return draft
    if (PROMPT_TEMPLATE_PLACEHOLDER in cleanTemplate) {
        return cleanTemplate.replace(PROMPT_TEMPLATE_PLACEHOLDER, draft.trim())
    }
    val cleanDraft = draft.trim()
    if (cleanDraft.isEmpty()) return cleanTemplate
    val separator = if (cleanTemplate.endsWith(":") || cleanTemplate.endsWith("：")) "\n" else "\n\n"
    return cleanTemplate + separator + cleanDraft
}

/** Short label for a custom template chip: its first line, clipped. */
fun promptTemplateLabel(template: String): String {
    val firstLine = template.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    val withoutPlaceholder = firstLine.replace(PROMPT_TEMPLATE_PLACEHOLDER, "").trim().trimEnd(':').trim()
    val label = withoutPlaceholder.ifEmpty { firstLine }
    return if (label.length <= MAX_LABEL_CHARS) label else label.take(MAX_LABEL_CHARS - 1).trimEnd() + "…"
}

private const val MAX_LABEL_CHARS = 28
