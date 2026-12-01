package org.example.samplemicroservice.boleto.events;

import java.util.UUID;
import org.example.samplemicroservice.boleto.application.BoletoTelemetry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/ops/kafka/replays")
@ConditionalOnProperty(name = "bpl.events.enabled", havingValue = "true")
class KafkaDltReplayController {
    private final KafkaDltReplay replays;
    private final BoletoTelemetry telemetry;

    KafkaDltReplayController(KafkaDltReplay replays, BoletoTelemetry telemetry) {
        this.replays = replays;
        this.telemetry = telemetry;
    }

    @PutMapping("/{requestId}")
    KafkaDltReplay.ReplayStatus replay(
            @PathVariable UUID requestId, @AuthenticationPrincipal Jwt operator, @RequestBody ReplayRequest request) {
        try {
            if (request.partition() == null || request.offset() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Partition and offset are required");
            }
            return replays.replay(requestId, operator.getSubject(), request.partition(), request.offset());
        } catch (ResponseStatusException rejected) {
            if (rejected.getStatusCode().is4xxClientError()) {
                telemetry.count("kafka.replay.rejected");
            }
            throw rejected;
        }
    }

    @GetMapping("/{requestId}")
    KafkaDltReplay.ReplayStatus status(@PathVariable UUID requestId) {
        return replays.status(requestId);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> rejected(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(exception.getBody());
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    ProblemDetail invalidRequest() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid replay request");
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ProblemDetail storageUnavailable() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Replay audit unavailable");
    }

    record ReplayRequest(Integer partition, Long offset) {}
}
