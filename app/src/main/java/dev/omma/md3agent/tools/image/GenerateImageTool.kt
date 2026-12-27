package dev.omma.md3agent.tools.image

import dev.omma.md3agent.data.attachments.AttachmentStore
import dev.omma.md3agent.data.images.ImageGenerationClient
import dev.omma.md3agent.data.images.ImageGenerationException
import dev.omma.md3agent.data.models.ModelCatalog
import dev.omma.md3agent.data.settings.PresetProviders
import dev.omma.md3agent.data.settings.SettingsRepository
import dev.omma.md3agent.data.settings.ToolSettings
import dev.omma.md3agent.llm.ToolSpec
import dev.omma.md3agent.tools.Tool
import dev.omma.md3agent.tools.ToolOutcome
import dev.omma.md3agent.tools.integerProperty
import dev.omma.md3agent.tools.objectSchema
import dev.omma.md3agent.tools.optionalInt
import dev.omma.md3agent.tools.optionalString
import dev.omma.md3agent.tools.requireString
import dev.omma.md3agent.tools.stringProperty
import kotlinx.serialization.json.JsonObject

/**
 * Generates a picture through the current provider's OpenAI-compatible
 * /images/generations endpoint and attaches it to the chat. The model to
 * call is, in order: the explicit "model" argument, the chat's current
 * model when it generates images, or the first image model in the
 * provider's catalogue (image models are kept in the catalogue, never
 * filtered out). When the provider has no image model or no such
 * endpoint, the error says so plainly.
 */
class GenerateImageTool(
    private val settings: SettingsRepository,
    private val catalog: ModelCatalog,
    private val client: ImageGenerationClient,
    private val attachments: AttachmentStore,
) : Tool {
    override val spec = ToolSpec(
        name = NAME,
        description = "Generates an image from a text prompt through the current provider and shows it in the chat. " +
            "Use when the user asks to draw, generate or create a picture. Write a detailed visual prompt " +
            "(subject, style, lighting, composition), in English unless the image must contain specific text. " +
            "Optionally name an image model of the current provider; otherwise one is picked automatically.",
        parameters = objectSchema(required = listOf("prompt")) {
            stringProperty("prompt", "Detailed description of the image to generate")
            stringProperty("model", "Image model id of the current provider, if the user named one")
            stringProperty("size", "Image size like 1024x1024 or 1024x1792, if the user asked for one")
            integerProperty("count", "How many variants, 1-4", minimum = 1, maximum = ImageGenerationClient.MAX_COUNT)
        },
    )

    override val timeoutMs: Long = TIMEOUT_MS

    override suspend fun execute(arguments: JsonObject, settings: ToolSettings): ToolOutcome {
        val prompt = arguments.requireString("prompt")
        val current = this.settings.current()
        val selection = current.activeSelection
            ?: return ToolOutcome.error("Не выбран провайдер и модель — генерация картинок недоступна")
        val provider = current.provider(selection.providerId)
            ?: return ToolOutcome.error("Текущий провайдер не найден — генерация картинок недоступна")

        val modelId = arguments.optionalString("model")
            ?: selection.modelId.takeIf { catalog.info(provider.id, it).traits.generatesImages }
            ?: pickImageModel(provider.id)
            ?: return ToolOutcome.error(
                "У провайдера «${provider.name}» нет image-модели в каталоге, рисовать нечем. " +
                    "Выбери провайдера с image-моделью (например, с моделью вида *-image) " +
                    "или укажи модель явно.",
            )

        val pictures = try {
            client.generate(
                provider = provider,
                modelId = modelId,
                prompt = prompt,
                count = arguments.optionalInt("count") ?: 1,
                size = arguments.optionalString("size"),
            )
        } catch (e: ImageGenerationException) {
            return ToolOutcome.error(e.message.orEmpty())
        }
        val attached = pictures.mapIndexed { index, picture ->
            attachments.importBytes(
                name = "generated-${index + 1}.${picture.extension}",
                bytes = picture.bytes,
                forModel = false,
            )
        }
        val revised = pictures.firstNotNullOfOrNull { it.revisedPrompt }
        return ToolOutcome(
            content = buildString {
                append("Generated ${attached.size} image(s) with model $modelId and attached them to the chat. ")
                append("Tell the user the picture is ready; do not describe it as if you could see it.")
                if (!revised.isNullOrBlank() && revised != prompt) append("\nProvider revised prompt: $revised")
            },
            attachments = attached,
        )
    }

    private suspend fun pickImageModel(providerId: String): String? {
        val cached = catalog.cachedModels(providerId)
        val fromCache = cached.firstOrNull { it.traits.generatesImages }?.id
            ?: PresetProviders.imageModels(cached.map { it.id }).firstOrNull()
        if (fromCache != null) return fromCache
        // Catalogue never fetched for this provider: one refresh, then give up.
        val provider = settings.current().provider(providerId) ?: return null
        val fetched = runCatching { catalog.refresh(provider) }.getOrDefault(emptyList())
        return fetched.firstOrNull { it.traits.generatesImages }?.id
            ?: PresetProviders.imageModels(fetched.map { it.id }).firstOrNull()
    }

    companion object {
        const val NAME = "generate_image"
        private const val TIMEOUT_MS = 240_000L
    }
}
