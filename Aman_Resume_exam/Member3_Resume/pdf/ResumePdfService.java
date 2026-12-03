package com.portfolio.pdf;

import com.portfolio.models.PortfolioEntity;
import com.portfolio.models.ProjectEntity;
import com.portfolio.models.UserEntity;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Service
public class ResumePdfService {

    private static final float PAGE_WIDTH = PDRectangle.LETTER.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.LETTER.getHeight();
    private static final float MARGIN = 44f;
    private static final float CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2);
    private static final float MIN_Y = 42f;

    private static final Color INDIGO = new Color(55, 48, 163);
    private static final Color SLATE_DARK = new Color(15, 23, 42);
    private static final Color SLATE_MUTED = new Color(71, 85, 105);
    private static final Color LINK_BLUE = new Color(37, 99, 235);
    private static final Color DIVIDER = new Color(203, 213, 225);

    public byte[] generateResumePdf(
            UserEntity user,
            PortfolioEntity portfolio,
            List<String> skills,
            List<ProjectEntity> selectedProjects
    ) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.LETTER);
            doc.addPage(page);

            PDType1Font fontBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font fontRegular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font fontOblique = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = PAGE_HEIGHT - MARGIN;

                // Header accent bar
                cs.setNonStrokingColor(INDIGO);
                cs.addRect(MARGIN, y + 8, CONTENT_WIDTH, 3.5f);
                cs.fill();
                y -= 14;

                // Name
                String displayName = sanitize(firstNonBlank(user.getDisplayName(), user.getGithubUsername()));
                cs.beginText();
                cs.setFont(fontBold, 20);
                cs.setNonStrokingColor(SLATE_DARK);
                cs.newLineAtOffset(MARGIN, y);
                cs.showText(displayName);
                cs.endText();
                y -= 16;

                // Username & headline / location
                String subline = "@" + sanitize(user.getGithubUsername());
                if (user.getLocation() != null && !user.getLocation().isBlank()) {
                    subline += "  |  " + sanitize(user.getLocation());
                }
                if (portfolio.getHeadline() != null && !portfolio.getHeadline().isBlank()) {
                    subline += "  |  " + sanitize(portfolio.getHeadline());
                }
                cs.beginText();
                cs.setFont(fontRegular, 9.5f);
                cs.setNonStrokingColor(SLATE_MUTED);
                cs.newLineAtOffset(MARGIN, y);
                cs.showText(truncateToWidth(subline, fontRegular, 9.5f, CONTENT_WIDTH));
                cs.endText();
                y -= 14;

                // Contact & Links row with clickable links
                y = drawContactLinksRow(page, cs, fontRegular, y, user, portfolio);
                y -= 8;

                // Divider
                drawHorizontalLine(cs, y);
                y -= 16;

                // Profile Summary
                y = drawSectionHeading(cs, fontBold, "PROFILE SUMMARY", y);
                String summary = sanitize(firstNonBlank(portfolio.getAboutText(), user.getBio(),
                        "Software developer building public open-source projects on GitHub."));
                y = drawWrappedText(cs, fontRegular, 9.5f, SLATE_DARK, summary, MARGIN, y, CONTENT_WIDTH, 13f, 4);
                y -= 8;

                // Technical Skills
                if (skills != null && !skills.isEmpty()) {
                    y = drawSectionHeading(cs, fontBold, "TECHNICAL SKILLS", y);
                    String skillLine = sanitize(String.join("  |  ", skills.stream().limit(16).toList()));
                    y = drawWrappedText(cs, fontRegular, 9.2f, SLATE_DARK, skillLine, MARGIN, y, CONTENT_WIDTH, 12.5f, 3);
                    y -= 8;
                }

                // GitHub Stats Summary line
                String statsLine = String.format(
                        "GitHub Snapshot: %d Public Repositories  |  %d Followers  |  %d Following",
                        user.getPublicRepos(), user.getFollowers(), user.getFollowing());
                cs.beginText();
                cs.setFont(fontOblique, 8.5f);
                cs.setNonStrokingColor(SLATE_MUTED);
                cs.newLineAtOffset(MARGIN, y);
                cs.showText(statsLine);
                cs.endText();
                y -= 16;

                // Featured Projects (up to 6, guaranteed one-page fit)
                y = drawSectionHeading(cs, fontBold, "FEATURED PROJECTS", y);

                List<ProjectEntity> projects = selectedProjects != null
                        ? selectedProjects.stream().limit(6).toList()
                        : List.of();

                if (projects.isEmpty()) {
                    y = drawWrappedText(cs, fontOblique, 9.5f, SLATE_MUTED,
                            "No public projects selected for this portfolio.", MARGIN, y, CONTENT_WIDTH, 13f, 2);
                } else {
                    for (ProjectEntity project : projects) {
                        if (y < MIN_Y + 42) {
                            break; // strict one-page overflow guard
                        }
                        y = drawProjectBlock(page, cs, fontBold, fontRegular, fontOblique, project, y);
                    }
                }

                // Footer
                cs.beginText();
                cs.setFont(fontOblique, 8f);
                cs.setNonStrokingColor(SLATE_MUTED);
                cs.newLineAtOffset(MARGIN, 24f);
                String footer = "Generated from public GitHub portfolio (/u/" + sanitize(portfolio.getSlug()) + ")";
                if (portfolio.isUsingDemoData()) {
                    footer += " [Includes labeled demo data]";
                }
                cs.showText(footer);
                cs.endText();
            }

            doc.save(out);
            return out.toByteArray();
        }
    }

    private float drawContactLinksRow(
            PDPage page,
            PDPageContentStream cs,
            PDType1Font font,
            float y,
            UserEntity user,
            PortfolioEntity portfolio
    ) throws IOException {
        List<LinkItem> items = new ArrayList<>();
        if (user.getGithubUrl() != null && !user.getGithubUrl().isBlank()) {
            items.add(new LinkItem("GitHub: " + sanitize(user.getGithubUrl()), user.getGithubUrl()));
        }
        if (portfolio.getContactEmail() != null && !portfolio.getContactEmail().isBlank()) {
            String email = sanitize(portfolio.getContactEmail());
            items.add(new LinkItem("Email: " + email, "mailto:" + email));
        }
        if (portfolio.getContactWebsite() != null && !portfolio.getContactWebsite().isBlank()) {
            String site = sanitize(portfolio.getContactWebsite());
            items.add(new LinkItem("Web: " + site, ensureHttp(site)));
        }
        if (portfolio.getContactLinkedin() != null && !portfolio.getContactLinkedin().isBlank()) {
            String li = sanitize(portfolio.getContactLinkedin());
            items.add(new LinkItem("LinkedIn", ensureHttp(li)));
        }
        if (portfolio.getContactTwitter() != null && !portfolio.getContactTwitter().isBlank()) {
            String tw = sanitize(portfolio.getContactTwitter());
            items.add(new LinkItem("X/Twitter", ensureHttp(tw)));
        }

        float x = MARGIN;
        float fontSize = 8.5f;
        for (int i = 0; i < items.size(); i++) {
            LinkItem item = items.get(i);
            String label = item.label();
            float width = font.getStringWidth(label) / 1000f * fontSize;
            if (x + width > MARGIN + CONTENT_WIDTH) {
                y -= 12f;
                x = MARGIN;
            }
            cs.beginText();
            cs.setFont(font, fontSize);
            cs.setNonStrokingColor(LINK_BLUE);
            cs.newLineAtOffset(x, y);
            cs.showText(label);
            cs.endText();

            addLinkAnnotation(page, x, y - 2, width, 11f, item.url());
            x += width + 14f;
        }
        return y - 10f;
    }

    private float drawProjectBlock(
            PDPage page,
            PDPageContentStream cs,
            PDType1Font fontBold,
            PDType1Font fontRegular,
            PDType1Font fontOblique,
            ProjectEntity project,
            float y
    ) throws IOException {
        String title = sanitize(firstNonBlank(project.getTitle(), project.getRepoName(), "Untitled Project"));
        String lang = sanitize(firstNonBlank(project.getLanguage(), "Multi-stack"));
        String metrics = String.format("%s  |  %d stars  |  %d forks", lang, project.getStars(), project.getForks());

        // Title on left
        cs.beginText();
        cs.setFont(fontBold, 10.5f);
        cs.setNonStrokingColor(SLATE_DARK);
        cs.newLineAtOffset(MARGIN, y);
        cs.showText(truncateToWidth(title, fontBold, 10.5f, CONTENT_WIDTH * 0.62f));
        cs.endText();

        // Metrics on right
        float metricsWidth = fontRegular.getStringWidth(metrics) / 1000f * 8.5f;
        cs.beginText();
        cs.setFont(fontRegular, 8.5f);
        cs.setNonStrokingColor(SLATE_MUTED);
        cs.newLineAtOffset(MARGIN + CONTENT_WIDTH - metricsWidth, y);
        cs.showText(metrics);
        cs.endText();

        y -= 12f;

        // Description (max 2 lines to preserve single-page budget)
        String desc = sanitize(firstNonBlank(project.getDescription(), "Public repository project."));
        y = drawWrappedText(cs, fontRegular, 9f, SLATE_DARK, desc, MARGIN, y, CONTENT_WIDTH, 11.5f, 2);

        // Repository clickable link
        if (project.getRepositoryUrl() != null && !project.getRepositoryUrl().isBlank()) {
            String repoUrl = sanitize(project.getRepositoryUrl());
            String displayUrl = truncateToWidth(repoUrl, fontOblique, 8f, CONTENT_WIDTH);
            float linkWidth = fontOblique.getStringWidth(displayUrl) / 1000f * 8f;

            cs.beginText();
            cs.setFont(fontOblique, 8f);
            cs.setNonStrokingColor(LINK_BLUE);
            cs.newLineAtOffset(MARGIN, y);
            cs.showText(displayUrl);
            cs.endText();

            addLinkAnnotation(page, MARGIN, y - 2, linkWidth, 10f, ensureHttp(project.getRepositoryUrl()));
            y -= 13f;
        } else {
            y -= 6f;
        }

        return y - 3f;
    }

    private float drawSectionHeading(PDPageContentStream cs, PDType1Font fontBold, String heading, float y) throws IOException {
        cs.beginText();
        cs.setFont(fontBold, 10f);
        cs.setNonStrokingColor(INDIGO);
        cs.newLineAtOffset(MARGIN, y);
        cs.showText(heading);
        cs.endText();
        return y - 13f;
    }

    private void drawHorizontalLine(PDPageContentStream cs, float y) throws IOException {
        cs.setStrokingColor(DIVIDER);
        cs.setLineWidth(0.75f);
        cs.moveTo(MARGIN, y);
        cs.lineTo(MARGIN + CONTENT_WIDTH, y);
        cs.stroke();
    }

    private float drawWrappedText(
            PDPageContentStream cs,
            PDType1Font font,
            float fontSize,
            Color color,
            String text,
            float x,
            float y,
            float maxWidth,
            float leading,
            int maxLines
    ) throws IOException {
        List<String> lines = wrapLines(text, font, fontSize, maxWidth, maxLines);
        for (String line : lines) {
            if (y < MIN_Y) break;
            cs.beginText();
            cs.setFont(font, fontSize);
            cs.setNonStrokingColor(color);
            cs.newLineAtOffset(x, y);
            cs.showText(line);
            cs.endText();
            y -= leading;
        }
        return y;
    }

    private List<String> wrapLines(String text, PDType1Font font, float fontSize, float maxWidth, int maxLines) throws IOException {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) return result;

        String[] words = text.replaceAll("\\s+", " ").trim().split(" ");
        StringBuilder current = new StringBuilder();

        for (String word : words) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            float width = font.getStringWidth(candidate) / 1000f * fontSize;
            if (width <= maxWidth) {
                current.setLength(0);
                current.append(candidate);
            } else {
                if (!current.isEmpty()) {
                    result.add(current.toString());
                    if (result.size() >= maxLines) {
                        int lastIdx = result.size() - 1;
                        result.set(lastIdx, truncateToWidth(result.get(lastIdx) + "...", font, fontSize, maxWidth));
                        return result;
                    }
                    current.setLength(0);
                    current.append(truncateToWidth(word, font, fontSize, maxWidth));
                } else {
                    result.add(truncateToWidth(word, font, fontSize, maxWidth));
                    if (result.size() >= maxLines) return result;
                }
            }
        }
        if (!current.isEmpty() && result.size() < maxLines) {
            result.add(current.toString());
        }
        return result;
    }

    private String truncateToWidth(String text, PDType1Font font, float fontSize, float maxWidth) throws IOException {
        if (text == null) return "";
        if (font.getStringWidth(text) / 1000f * fontSize <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int end = text.length();
        while (end > 0) {
            String sub = text.substring(0, end) + ellipsis;
            if (font.getStringWidth(sub) / 1000f * fontSize <= maxWidth) {
                return sub;
            }
            end--;
        }
        return ellipsis;
    }

    private void addLinkAnnotation(PDPage page, float x, float y, float width, float height, String url) throws IOException {
        if (url == null || url.isBlank()) return;
        PDAnnotationLink link = new PDAnnotationLink();
        PDBorderStyleDictionary border = new PDBorderStyleDictionary();
        border.setWidth(0);
        link.setBorderStyle(border);
        link.setRectangle(new PDRectangle(x, y, Math.max(width, 10f), height));
        PDActionURI action = new PDActionURI();
        action.setURI(url.trim());
        link.setAction(action);
        page.getAnnotations().add(link);
    }

    private String sanitize(String input) {
        if (input == null) return "";
        String normalized = input
                .replace("•", "-")
                .replace("—", "-")
                .replace("–", "-")
                .replace("’", "'")
                .replace("‘", "'")
                .replace("“", "\"")
                .replace("”", "\"")
                .replace("…", "...");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c >= 32 && c <= 126) {
                sb.append(c);
            } else if (c == '\n' || c == '\r' || c == '\t') {
                sb.append(' ');
            }
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return "";
    }

    private String ensureHttp(String url) {
        String u = url.trim();
        if (u.startsWith("http://") || u.startsWith("https://") || u.startsWith("mailto:")) {
            return u;
        }
        return "https://" + u;
    }

    private record LinkItem(String label, String url) {}
}
