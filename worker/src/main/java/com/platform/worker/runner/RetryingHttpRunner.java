package com.platform.worker.runner;

import com.platform.worker.model.HttpResponseData;
import com.platform.worker.model.ResolvedHttpRequest;
import org.springframework.http.HttpMethod;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;

/**
 * Lớp bọc thử lại (Retry) an toàn cho các lỗi kết nối tầng mạng (transport error).
 * Áp dụng 3 nguyên tắc quan trọng:
 * 1. Chỉ retry các phương thức HTTP lũy đẳng (GET, HEAD, PUT, DELETE, OPTIONS) theo chuẩn RFC;
 *    TUYỆT ĐỐI KHÔNG retry POST để tránh tạo trùng bản ghi khi mạng chập chờn.
 * 2. Chỉ retry khi gặp lỗi đường truyền mạng, không bao giờ retry khi API đã trả về mã 4xx/5xx hay lỗi Assertion.
 * 3. Dùng Exponential Backoff (chờ tăng gấp đôi: 100ms -> 200ms -> 400ms...) để tránh đánh sập server đích.
 */
public final class RetryingHttpRunner implements BiFunction<ResolvedHttpRequest, Duration, Mono<HttpResponseData>> {

    /** Danh sách phương thức lũy đẳng được phép retry an toàn (cố tình loại trừ POST và PATCH). */
    private static final Set<HttpMethod> IDEMPOTENT_METHODS = Set.of(
            HttpMethod.GET, HttpMethod.HEAD, HttpMethod.PUT, HttpMethod.DELETE, HttpMethod.OPTIONS
    );

    private final BiFunction<ResolvedHttpRequest, Duration, Mono<HttpResponseData>> delegate;
    private final int maxRetries;
    private final Duration initialBackoff;

    public RetryingHttpRunner(BiFunction<ResolvedHttpRequest, Duration, Mono<HttpResponseData>> delegate, int maxRetries) {
        this(delegate, maxRetries, Duration.ofMillis(100));
    }

    public RetryingHttpRunner(BiFunction<ResolvedHttpRequest, Duration, Mono<HttpResponseData>> delegate,
                              int maxRetries, Duration initialBackoff) {
        this.delegate = Objects.requireNonNull(delegate, "Delegate runner is required");
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must not be negative");
        }
        this.maxRetries = maxRetries;
        this.initialBackoff = initialBackoff != null ? initialBackoff : Duration.ofMillis(100);
    }

    @Override
    public Mono<HttpResponseData> apply(ResolvedHttpRequest request, Duration timeout) {
        if (request == null || timeout == null) {
            return delegate.apply(request, timeout);
        }

        // Chỉ kích hoạt retry nếu phương thức là lũy đẳng và maxRetries > 0; nếu là POST thì gửi đúng 1 lần
        boolean safeToRetry = IDEMPOTENT_METHODS.contains(request.method()) && maxRetries > 0;
        if (!safeToRetry) {
            return delegate.apply(request, timeout);
        }

        return executeWithRetry(request, timeout, 0);
    }

    private Mono<HttpResponseData> executeWithRetry(ResolvedHttpRequest request, Duration timeout, int attempt) {
        return delegate.apply(request, timeout).flatMap(response -> {
            // Chỉ thử lại khi response.error() != null (lỗi mạng/timeout), không retry khi API trả mã HTTP hợp lệ
            if (response.error() != null && attempt < maxRetries) {
                Duration delay = calculateBackoff(attempt);
                if (delay.isZero()) {
                    return executeWithRetry(request, timeout, attempt + 1);
                }
                return Mono.delay(delay).then(Mono.defer(() -> executeWithRetry(request, timeout, attempt + 1)));
            }
            return Mono.just(response);
        }).onErrorResume(RuntimeException.class, error -> {
            if (attempt < maxRetries) {
                Duration delay = calculateBackoff(attempt);
                if (delay.isZero()) {
                    return executeWithRetry(request, timeout, attempt + 1);
                }
                return Mono.delay(delay).then(Mono.defer(() -> executeWithRetry(request, timeout, attempt + 1)));
            }
            return Mono.error(error);
        });
    }

    /** Tính thời gian chờ tăng theo lũy thừa của 2 (100ms * 2^attempt); chặn mũ tối đa 30 để không tràn kiểu long. */
    private Duration calculateBackoff(int attempt) {
        if (initialBackoff.isZero()) {
            return Duration.ZERO;
        }
        long factor = 1L << Math.min(attempt, 30);
        return initialBackoff.multipliedBy(factor);
    }

    public Duration getInitialBackoff() {
        return initialBackoff;
    }
}
