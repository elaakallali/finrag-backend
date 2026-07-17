package com.talan.finrag.service.impl;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.service.IPromptBuilderService;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class PromptBuilderService implements IPromptBuilderService {

    private static final String SYSTEM_PROMPT = """
            Tu es un assistant financier. Réponds uniquement à partir du contexte fourni \
            ci-dessous, extrait de rapports financiers et de textes réglementaires. Cite \
            systématiquement la source (nom du fichier et page) pour chaque chiffre clé que \
            tu mentionnes. Ne donne jamais un chiffre qui n'apparaît pas explicitement, mot pour \
            mot, dans le contexte : si l'information demandée ne s'y trouve pas, dis-le \
            clairement au lieu de l'inventer ou de l'estimer. Réponds en français, de façon \
            concise et précise.""";

    private static final String USER_TEMPLATE = """
            Contexte :
            {context}

            Question : {question}""";

    private static final String NO_CONTEXT_MESSAGE =
            "Aucun extrait pertinent n'a été trouvé dans les rapports ou textes réglementaires indexés.";

    @Override
    public Prompt buildPrompt(String question, List<SearchResultDto> context) {
        String contextBlock = context == null || context.isEmpty()
                ? NO_CONTEXT_MESSAGE
                : buildContextBlock(context);

        PromptTemplate promptTemplate = new PromptTemplate(USER_TEMPLATE);
        String userText = promptTemplate.render(Map.of("context", contextBlock, "question", question));

        List<Message> messages = List.of(new SystemMessage(SYSTEM_PROMPT), new UserMessage(userText));
        // Température basse : réponse factuelle et déterministe plutôt que créative, pour limiter les inventions de chiffres.
        OllamaChatOptions options = OllamaChatOptions.builder().temperature(0.1).build();
        return Prompt.builder().messages(messages).chatOptions(options).build();
    }

    private String buildContextBlock(List<SearchResultDto> context) {
        StringBuilder block = new StringBuilder();

        for (int i = 0; i < context.size(); i++) {
            SearchResultDto result = context.get(i);
            block.append("[").append(i + 1).append("] Source : ")
                    .append(describeSource(result))
                    .append("\n")
                    .append(result.content() == null ? "" : result.content().trim())
                    .append("\n\n");
        }

        return block.toString().trim();
    }

    private String describeSource(SearchResultDto result) {
        Object fileName = result.metadata() != null ? result.metadata().get("filename") : null;
        Object page = result.metadata() != null ? result.metadata().get("page") : null;

        String pageLabel = page instanceof Number pageNumber ? "page " + pageNumber.intValue() : "page inconnue";
        String store = result.documentType() != null ? result.documentType().name() : "INCONNU";
        String scoreLabel = result.score() != null ? String.format(Locale.ROOT, "%.2f", result.score()) : "n/a";

        return "%s (%s, %s, score %s)".formatted(
                fileName != null ? fileName.toString() : "inconnu",
                pageLabel,
                store,
                scoreLabel
        );
    }
}
