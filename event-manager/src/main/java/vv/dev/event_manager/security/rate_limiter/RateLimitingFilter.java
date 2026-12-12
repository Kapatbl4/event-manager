package vv.dev.event_manager.security.rate_limiter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private final StringRedisTemplate stringRedisTemplate;
    private final RateLimiterProperties rateLimiterProperties;

    public RateLimitingFilter(
            StringRedisTemplate stringRedisTemplate,
            RateLimiterProperties rateLimiterProperties
    ) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.rateLimiterProperties = rateLimiterProperties;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String clientIp = request.getRemoteAddr();
        long now = System.currentTimeMillis();

        long currentWindowIndex = now / rateLimiterProperties.getIntervalSizeMs();
        long previousWindowIndex = currentWindowIndex - 1;

        String currentKey = "rate_limit:" + clientIp + ":" + currentWindowIndex;
        String previousKey = "rate_limit:" + clientIp + ":" + previousWindowIndex;

        String currentStr = stringRedisTemplate.opsForValue().get(currentKey);
        String previousStr = stringRedisTemplate.opsForValue().get(previousKey);

        long currentCount = currentStr != null ? Long.parseLong(currentStr) : 0;
        long previousCount = previousStr != null ? Long.parseLong(previousStr) : 0;

        long msPassedInCurrent = now % rateLimiterProperties.getIntervalSizeMs();
        double weight = 1.0 - ((double) msPassedInCurrent / rateLimiterProperties.getIntervalSizeMs());

        long totalCount = currentCount + (long) (previousCount * weight);

        if (totalCount >= rateLimiterProperties.getLimit()) {
            response.setStatus(429);
            response.getWriter().write("Too many requests. Please try again later.");
            return;
        }

        stringRedisTemplate.opsForValue().increment(currentKey);
        if (currentCount == 0) {
            stringRedisTemplate.expire(currentKey, Duration.ofMillis(rateLimiterProperties.getIntervalSizeMs() * 2));
        }

        filterChain.doFilter(request, response);
    }
}
