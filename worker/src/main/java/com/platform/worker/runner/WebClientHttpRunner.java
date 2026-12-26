package com.platform.worker.runner;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.worker.model.HttpResponseData;
import com.platform.worker.model.ResolvedHttpRequest;
import io.netty.channel.ChannelOption;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.BodyExtractors;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.nio.charset.Charset;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Bộ gửi HTTP request bất đồng bộ sử dụng Spring WebClient (Reactor Netty).
 * Lớp này chỉ chịu trách nhiệm gửi HTTP, đo thời gian phản hồi theo mili giây và gom kết quả thô (HttpResponseData),
 * không tự chấm Assertion hay quyết định PASSED/FAILED.
 * Điểm quan trọng: giữ trọn vẹn mã trạng thái 4xx/5xx cùng thân JSON (không ném exception mất body như RestTemplate).
 */
public final class WebClientHttpRunner {

    /** Giới hạn tối đa dung lượng 1 phản hồi đọc vào RAM (1 MB) để tránh tràn bộ nhớ (OutOfMemoryError). */
    private static final int MAX_RESPONSE_BYTES = 1024 * 1024;
    private final ObjectMapper mapper;
    private final WebClient client;
    private final int maxResponseBytes;

    public WebClientHttpRunner(ObjectMapper mapper) {
        this(mapper, MAX_RESPONSE_BYTES);
    }

    public WebClientHttpRunner(ObjectMapper mapper, int maxResponseBytes) {
        if (mapper == null) {
            throw new IllegalArgumentException("ObjectMapper is required");
        }
        if (maxResponseBytes <= 0) {
            throw new IllegalArgumentException("Response byte limit must be positive");
        }
        this.mapper = mapper;
        this.maxResponseBytes = maxResponseBytes;
        // Cấu hình Netty HTTP Client:
        // - followRedirect(false): không tự nhảy theo 301/302 để giữ nguyên mã trạng thái gốc cho Assertion chấm & tránh SSRF.
        // - disableRetry(true): tắt retry ngầm của Netty để kiểm soát hoàn toàn bằng RetryingHttpRunner (cấm retry POST).
        // - CONNECT_TIMEOUT_MILLIS = 10_000 (10s): tránh treo kết nối TCP vô hạn khi máy chủ đích không phản hồi.
        HttpClient transport = HttpClient.newConnection()
                .followRedirect(false).disableRetry(true).compress(false)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 10_000);
        client = WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(transport))
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(maxResponseBytes))
                .build();
    }

    /**
     * Thực thi một yêu cầu HTTP và trả về Mono<HttpResponseData>.
     * Lỗi cấu hình đầu vào sẽ ném ngoại lệ ngay; còn lỗi chạy mạng/timeout/vượt dung lượng được gói thành HttpResponseData có trường error.
     */
    public Mono<HttpResponseData> execute(ResolvedHttpRequest request, Duration timeout) {
        if (request == null) {
            throw new IllegalArgumentException("Resolved request is required");
        }
        if (timeout == null || timeout.isNegative() || timeout.isZero()
                || timeout.compareTo(Duration.ofNanos(Long.MAX_VALUE)) > 0) {
            throw new IllegalArgumentException("Timeout must be positive and representable in nanoseconds");
        }
        validateRequest(request);
        byte[] body = serializeBody(request.body());
        return Mono.defer(() -> {
            // Dùng System.nanoTime() (đồng hồ đơn điệu) để đo độ trễ chính xác, không bị ảnh hưởng khi đồng hồ hệ thống đổi giờ
            long start = System.nanoTime();
            ExchangeState state = new ExchangeState();
            WebClient.RequestBodySpec spec = client.method(request.method()).uri(request.uri())
                    .headers(headers -> request.headers().forEach(headers::addAll));
            WebClient.RequestHeadersSpec<?> outgoing = body == null ? spec : spec.bodyValue(body);
            return outgoing.exchangeToMono(response -> {
                state.headers = response.headers().asHttpHeaders();
                state.status = response.statusCode().value();
                // Đọc trực tiếp buffer byte thô (có giới hạn maxResponseBytes) và tự giải phóng bộ nhớ trong khối finally
                // để kiểm soát chặt charset lỗi và thân phản hồi rỗng (như 204 No Content).
                return DataBufferUtils.join(response.body(BodyExtractors.toDataBuffers()), maxResponseBytes)
                        .map(buffer -> {
                            try {
                                byte[] bytes = new byte[buffer.readableByteCount()];
                                buffer.read(bytes);
                                return bytes;
                            } finally {
                                DataBufferUtils.release(buffer);
                            }
                        }).defaultIfEmpty(new byte[0])
                        .map(bytes -> state.result(decode(bytes, response.headers().asHttpHeaders()),
                                elapsedMs(start), null));
            }).timeout(timeout)
                    .onErrorResume(Exception.class, error -> Mono.just(state.result(null, elapsedMs(start),
                            error instanceof TimeoutException ? "HTTP exchange timed out"
                                    : error instanceof DataBufferLimitException ? "HTTP response exceeded size limit"
                                    : error instanceof ResponseDecodingException ? "HTTP response decoding failed"
                                    : state.status == null ? "HTTP transport failed" : "HTTP response read failed")));
        });
    }

    /** Giải mã mảng byte phản hồi sang chuỗi theo charset trong Content-Type (mặc định UTF-8); trả chuỗi rỗng nếu 0 byte. */
    private static String decode(byte[] bytes, HttpHeaders headers) {
        if (bytes.length == 0) {
            return "";
        }
        try {
            MediaType contentType = headers.getContentType();
            Charset charset = contentType == null || contentType.getCharset() == null
                    ? StandardCharsets.UTF_8 : contentType.getCharset();
            return charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException | IllegalArgumentException error) {
            throw new ResponseDecodingException();
        }
    }

    private static final class ResponseDecodingException extends RuntimeException {
        private ResponseDecodingException() {
            super("HTTP response decoding failed");
        }
    }

    /** Kiểm tra tính hợp lệ của phương thức HTTP (cấm CONNECT) và tên/giá trị Header (cấm ghi đè Host, Content-Length, Transfer-Encoding). */
    private void validateRequest(ResolvedHttpRequest request) {
        if (!request.method().name().matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+")
                || "CONNECT".equalsIgnoreCase(request.method().name())) {
            throw new IllegalArgumentException("Unsupported HTTP method");
        }
        request.headers().forEach((name, values) -> {
            if (!name.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]+")) {
                throw new IllegalArgumentException("Invalid HTTP header name");
            }
            if (HttpHeaders.HOST.equalsIgnoreCase(name) || HttpHeaders.CONTENT_LENGTH.equalsIgnoreCase(name)
                    || HttpHeaders.TRANSFER_ENCODING.equalsIgnoreCase(name)) {
                throw new IllegalArgumentException("Custom HTTP authority or framing headers are unsupported");
            }
            if (values.stream().anyMatch(value -> value.chars()
                    .anyMatch(c -> (c < 32 && c != '\t') || c == 127))) {
                throw new IllegalArgumentException("Invalid HTTP header value");
            }
        });
    }

    private byte[] serializeBody(JsonNode body) {
        if (body == null) {
            return null;
        }
        try {
            return mapper.writeValueAsBytes(body);
        } catch (JsonProcessingException error) {
            throw new IllegalArgumentException("Request body cannot be serialized as JSON");
        }
    }

    private static long elapsedMs(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    /** Trạng thái nội bộ của riêng một lần gọi HTTP, không bao giờ dùng chung giữa các lần chạy. */
    private static final class ExchangeState {
        private volatile Integer status;
        private Map<String, List<String>> headers = Map.of();

        private HttpResponseData result(String body, long elapsed, String error) {
            // Biến status là volatile giúp đồng bộ trạng thái/headers an toàn khi luồng timeout xảy ra
            Integer knownStatus = status;
            return new HttpResponseData(knownStatus, knownStatus == null ? Map.of() : headers, body, elapsed, error);
        }
    }
}