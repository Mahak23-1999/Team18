package com.portfolio.templates;

import com.portfolio.models.TemplateInfo;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TemplateRegistry {

    private static final List<TemplateInfo> TEMPLATES = List.of(
            new TemplateInfo(
                    "modern",
                    "Modern Developer",
                    "Clean white background, blue and indigo accents, professional cards, and minimal typography.",
                    "Crisp SaaS-inspired developer layout with structured project cards and clear hierarchy.",
                    "#4F46E5"
            ),
            new TemplateInfo(
                    "creative",
                    "Creative Developer",
                    "Vibrant colors, gradient accents, interactive project cards, and modern visual hierarchy.",
                    "Expressive showcase layout with dynamic gradients, bold badges, and rich project highlights.",
                    "#0EA5E9"
            ),
            new TemplateInfo(
                    "minimal",
                    "Minimal Professional",
                    "Neutral colors, compact layout, resume-oriented design, and elegant typography.",
                    "Editorial monochrome aesthetic crafted for recruiters and rapid technical scanning.",
                    "#1E293B"
            )
    );

    public List<TemplateInfo> getAllTemplates() {
        return TEMPLATES;
    }

    public String normalizeTemplateId(String template) {
        if (template == null || template.isBlank()) {
            return "modern";
        }
        String lower = template.trim().toLowerCase();
        return TEMPLATES.stream()
                .map(TemplateInfo::id)
                .filter(id -> id.equals(lower))
                .findFirst()
                .orElse("modern");
    }
}
