package com.talan.finrag.websocket;

import com.talan.finrag.dto.IngestionProgressResponseDto;
import com.talan.finrag.service.IAsyncIngestionService;
import com.talan.finrag.service.IngestionProgressSocketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.socket.CloseStatus;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketSession;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

@Slf4j
@Component
@RequiredArgsConstructor
public class IngestionProgressWebSocketHandler implements WebSocketHandler {

    private final IngestionProgressSocketService ingestionProgressSocketService;
    private final IAsyncIngestionService asyncIngestionService;

    @Override
    public Mono<Void> handle(WebSocketSession session) {
        String jobId = UriComponentsBuilder.fromUri(session.getHandshakeInfo().getUri())
                .build()
                .getQueryParams()
                .getFirst("jobId");

        if (jobId == null || jobId.isBlank()) {
            return session.close(CloseStatus.BAD_DATA)
                    .then(Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing jobId")));
        }

        IngestionProgressResponseDto snapshot = asyncIngestionService.getProgress(jobId).orElse(null);
        IngestionProgressSocketService.JobSubscription subscription =
                ingestionProgressSocketService.openSubscription(jobId, snapshot);

        Mono<Void> outbound = session.send(subscription.messages()
                .map(session::textMessage));

        Mono<Void> inbound = session.receive().then();

        return outbound.and(inbound)
                .doOnError(exception -> log.warn("WebSocket transport error on session {}", session.getId(), exception))
                .doFinally(signalType -> ingestionProgressSocketService.unregister(subscription));
    }
}
