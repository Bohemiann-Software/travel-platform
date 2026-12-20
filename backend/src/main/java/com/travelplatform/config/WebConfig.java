package com.travelplatform.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Serves the uploaded pictures from their folder. It reads the folder from the setting itself (and does not use the
 * upload service), so that the web layer alone can still start in the controller tests.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final Path uploads;

    public WebConfig(@Value("${app.uploads.dir:./uploads}") String directory) {
        this.uploads = Path.of(directory).toAbsolutePath().normalize();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = uploads.toUri().toString();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location.endsWith("/") ? location : location + "/")
                .setCacheControl(CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic());
    }
}
