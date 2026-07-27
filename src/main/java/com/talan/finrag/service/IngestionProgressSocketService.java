package com.talan.finrag.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.dto.IngestionProgressResponseDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionProgressSocketService {

    private final ObjectMapper objectMapper;
    private final ConcurrentMap<String, Set<Sinks.Many<String>>> sinksByJobId = new ConcurrentHashMap<>();

    public JobSubscription openSubscription(String jobId, IngestionProgressResponseDto snapshot) {
        Sinks.Many<String> sink = Sinks.many().multicast().onBackpressureBuffer();
        sinksByJobId.computeIfAbsent(jobId, ignored -> ConcurrentHashMap.newKeySet()).add(sink);

        Flux<String> liveMessages = sink.asFlux()
                .doFinally(signalType -> unregister(jobId, sink));

        if (snapshot == null) {
            return new JobSubscription(jobId, sink, liveMessages);
        }

        return new JobSubscription(jobId, sink, Flux.concat(
                Flux.just(serialize(snapshot)),
                liveMessages
        ));
    }

    public void publish(String jobId, IngestionProgressResponseDto progress) {
        Set<Sinks.Many<String>> sinks = sinksByJobId.get(jobId);
        if (sinks == null || sinks.isEmpty()) {
            return;
        }

        String payload = serialize(progress);
        for (Sinks.Many<String> sink : sinks) {
            Sinks.EmitResult result = sink.tryEmitNext(payload);
            if (result.isFailure()) {
                unregister(jobId, sink);
            }
        }
    }

    public void unregister(JobSubscription subscription) {
        unregister(subscription.jobId(), subscription.sink());
    }

    private void unregister(String jobId, Sinks.Many<String> sink) {
        Set<Sinks.Many<String>> sinks = sinksByJobId.get(jobId);
        if (sinks == null) {
            return;
        }

        sinks.remove(sink);
        if (sinks.isEmpty()) {
            sinksByJobId.remove(jobId, sinks);
        }
    }

    private String serialize(IngestionProgressResponseDto progress) {
        try {
            return objectMapper.writeValueAsString(progress);
        }
        catch (Exception exception) {
            log.warn("Unable to serialize ingestion progress", exception);
            return "{\"status\":\"ERROR\",\"message\":\"Unable to serialize ingestion progress.\"}";
        }
    }

    public record JobSubscription(
            String jobId,
            Sinks.Many<String> sink,
            Flux<String> messages
    ) {
    }
}
