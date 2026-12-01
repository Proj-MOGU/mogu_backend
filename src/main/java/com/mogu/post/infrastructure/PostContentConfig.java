package com.mogu.post.infrastructure;

import com.mogu.post.domain.PostContentPolicy;
import com.mogu.post.domain.PostTextNormalizer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

@Configuration(proxyBeanMethods = false)
public class PostContentConfig {
    @Bean
    public PostContentPolicy postContentPolicy() {
        return new PostContentPolicy(
                load("forbidden-words.txt"),
                load("forbidden-word-exceptions.txt"),
                load("prohibited-items.txt"),
                load("prohibited-item-exceptions.txt"));
    }

    private Set<String> load(String filename) {
        return load(new ClassPathResource("post/" + filename));
    }

    static Set<String> load(Resource resource) {
        int lineNumber = 0;
        Set<String> values = new HashSet<>();
        try (var reader =
                new BufferedReader(new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                line = line.strip();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String normalized = PostTextNormalizer.forKeywords(line);
                if (normalized.codePointCount(0, normalized.length()) < 2) {
                    throw new IllegalStateException(resource.getFilename() + ":" + lineNumber);
                }
                values.add(normalized);
            }
        } catch (IOException exception) {
            throw new IllegalStateException(resource.getFilename() + ":" + lineNumber);
        }
        return Set.copyOf(values);
    }
}
