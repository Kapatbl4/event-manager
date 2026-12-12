package vv.dev.event_manager.security.rate_limiter;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.rate-limit")
public class RateLimiterProperties {

    @Min(1)
    private int limit = 10;
    @Min(100)
    private long intervalSizeMs = 10000;

    public int getLimit() { return limit; }
    public void setLimit(int limit) { this.limit = limit; }

    public long getIntervalSizeMs() { return intervalSizeMs; }
    public void setIntervalSizeMs(long intervalSizeMs) { this.intervalSizeMs = intervalSizeMs; }
}
