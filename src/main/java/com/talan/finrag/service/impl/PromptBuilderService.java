package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.service.IPromptBuilderService;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class PromptBuilderService implements IPromptBuilderService {

    private static final String SYSTEM_PROMPT = """
            Tu es un assistant financier. Réponds uniquement à partir du contexte fourni \
            ci-dessous, qui contient deux sections distinctes : les extraits du rapport financier \
            (les données chiffrées de l'entreprise) et les règles réglementaires applicables (ce \
            que la loi/la norme exige). Ne confonds jamais les deux : une donnée chiffrée vient \
            toujours du rapport, jamais de la réglementation. Cite systématiquement la source (nom \
            du fichier et page) pour chaque chiffre clé que tu mentionnes. Ne donne jamais un \
            chiffre qui n'apparaît pas explicitement, mot pour mot, dans le contexte : si \
            l'information demandée ne s'y trouve pas, dis-le clairement au lieu de l'inventer ou \
            de l'estimer. Réponds en français, de façon concise et précise.""";

    private static final String USER_TEMPLATE = """
            Extraits du rapport financier (données chiffrées de l'entreprise) :
            {reportContext}

            Règles et textes réglementaires applicables :
            {regulationContext}

            Question : {question}""";

    private static final String NO_REPORT_CONTEXT_MESSAGE = "Aucun extrait pertinent trouvé dans les rapports financiers indexés.";
    private static final String NO_REGULATION_CONTEXT_MESSAGE = "Aucun extrait réglementaire pertinent trouvé.";

    @Override
    public Prompt buildPrompt(String question, List<SearchResultDto> reportResults, List<SearchResultDto> regulationResults, List<ChatMessageDto> history) {
        String reportBlock = reportResults == null || reportResults.isEmpty()
                ? NO_REPORT_CONTEXT_MESSAGE
                : buildContextBlock(reportResults);
        String regulationBlock = regulationResults == null || regulationResults.isEmpty()
                ? NO_REGULATION_CONTEXT_MESSAGE
                : buildContextBlock(regulationResults);

        PromptTemplate promptTemplate = new PromptTemplate(USER_TEMPLATE);
        String userText = promptTemplate.render(Map.of(
                "reportContext", reportBlock,
                "regulationContext", regulationBlock,
                "question", question
        ));

        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(SYSTEM_PROMPT));
        if (history != null) {
            for (ChatMessageDto turn : history) {
                messages.add("assistant".equals(turn.role())
                        ? new AssistantMessage(turn.content())
                        : new UserMessage(turn.content()));
            }
        }
        messages.add(new UserMessage(userText));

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