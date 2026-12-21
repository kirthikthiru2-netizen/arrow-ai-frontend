package com.arrowai.app.util;

import android.content.Context;
import android.graphics.Typeface;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.arrowai.app.R;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.noties.markwon.AbstractMarkwonPlugin;
import io.noties.markwon.Markwon;
import io.noties.markwon.core.MarkwonTheme;
import io.noties.markwon.syntax.Prism4jThemeDarkula;
import io.noties.markwon.syntax.SyntaxHighlightPlugin;
import io.noties.prism4j.GrammarLocator;
import io.noties.prism4j.Prism4j;

/**
 * Renders Markdown and syntax-highlighted code blocks into Android XML TextViews using Markwon + Prism4j.
 */
public final class MarkdownRenderer {

    private static final Pattern CODE_BLOCK_PATTERN =
            Pattern.compile("```([a-zA-Z0-9_+-]*)\\s*\\n([\\s\\S]*?)```");

    private final Markwon markwon;

    public MarkdownRenderer(@NonNull Context context) {
        Prism4j prism4j = new Prism4j(new ArrowGrammarLocator());
        int codeBg = ContextCompat.getColor(context, R.color.arrow_code_bg);
        int linkColor = ContextCompat.getColor(context, R.color.arrow_cyan);
        int quoteColor = ContextCompat.getColor(context, R.color.arrow_purple);

        this.markwon = Markwon.builder(context.getApplicationContext())
                .usePlugin(new AbstractMarkwonPlugin() {
                    @Override
                    public void configureTheme(@NonNull MarkwonTheme.Builder builder) {
                        builder.codeBackgroundColor(codeBg)
                                .codeBlockBackgroundColor(codeBg)
                                .codeBlockTypeface(Typeface.MONOSPACE)
                                .codeTypeface(Typeface.MONOSPACE)
                                .linkColor(linkColor)
                                .blockQuoteColor(quoteColor)
                                .headingBreakHeight(0);
                    }
                })
                .usePlugin(SyntaxHighlightPlugin.create(prism4j, Prism4jThemeDarkula.create()))
                .build();
    }

    public void render(@NonNull TextView target, @Nullable String markdown) {
        String safeText = markdown == null ? "" : markdown;
        markwon.setMarkdown(target, safeText);
    }

    public static boolean containsCodeBlock(@Nullable String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            return false;
        }
        return CODE_BLOCK_PATTERN.matcher(markdown).find();
    }

    @Nullable
    public static CodeSnippet extractFirstCodeBlock(@Nullable String markdown) {
        if (markdown == null) {
            return null;
        }
        Matcher matcher = CODE_BLOCK_PATTERN.matcher(markdown);
        if (matcher.find()) {
            String lang = matcher.group(1);
            String code = matcher.group(2);
            return new CodeSnippet(
                    lang == null || lang.trim().isEmpty() ? "text" : lang.trim(),
                    code == null ? "" : code.trim()
            );
        }
        return null;
    }

    public static final class CodeSnippet {
        public final String language;
        public final String code;

        public CodeSnippet(String language, String code) {
            this.language = language;
            this.code = code;
        }
    }

    /**
     * Pure-Java Prism4j grammar locator covering common programming languages without annotation processing.
     */
    private static final class ArrowGrammarLocator implements GrammarLocator {

        private static final Set<String> LANGUAGES = new HashSet<>(Arrays.asList(
                "java", "c", "cpp", "javascript", "js", "ts", "typescript",
                "python", "py", "json", "xml", "html", "bash", "sh", "sql", "kotlin"
        ));

        @NonNull
        @Override
        public Set<String> languages() {
            return LANGUAGES;
        }

        @Nullable
        @Override
        public Prism4j.Grammar grammar(@NonNull Prism4j prism4j, @NonNull String language) {
            String lang = language.toLowerCase();
            if ("json".equals(lang)) {
                return Prism4j.grammar("json",
                        Prism4j.token("property", Prism4j.pattern(Pattern.compile("\"(?:\\\\.|[^\\\\\"\r\n])*\"(?=\\s*:)"))),
                        Prism4j.token("string", Prism4j.pattern(Pattern.compile("\"(?:\\\\.|[^\\\\\"\r\n])*\""), false, true)),
                        Prism4j.token("number", Prism4j.pattern(Pattern.compile("-?\\b\\d+(?:\\.\\d+)?(?:e[+-]?\\d+)?\\b", Pattern.CASE_INSENSITIVE))),
                        Prism4j.token("boolean", Prism4j.pattern(Pattern.compile("\\b(?:true|false)\\b"))),
                        Prism4j.token("null", Prism4j.pattern(Pattern.compile("\\bnull\\b"))),
                        Prism4j.token("punctuation", Prism4j.pattern(Pattern.compile("[{}\\[\\],:]")))
                );
            }
            if ("python".equals(lang) || "py".equals(lang)) {
                return Prism4j.grammar("python",
                        Prism4j.token("comment", Prism4j.pattern(Pattern.compile("#.*"))),
                        Prism4j.token("string", Prism4j.pattern(Pattern.compile("(\"\"\"[\\s\\S]*?\"\"\"|'''[\\s\\S]*?'''|\"(?:\\\\.|[^\\\\\"])*\"|'(?:\\\\.|[^\\\\'])*')"), false, true)),
                        Prism4j.token("keyword", Prism4j.pattern(Pattern.compile("\\b(?:and|as|assert|async|await|break|class|continue|def|del|elif|else|except|finally|for|from|global|if|import|in|is|lambda|nonlocal|not|or|pass|raise|return|try|while|with|yield)\\b"))),
                        Prism4j.token("boolean", Prism4j.pattern(Pattern.compile("\\b(?:True|False|None)\\b"))),
                        Prism4j.token("number", Prism4j.pattern(Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b"))),
                        Prism4j.token("operator", Prism4j.pattern(Pattern.compile("[-+*/%=<>!&|^~@]+"))),
                        Prism4j.token("punctuation", Prism4j.pattern(Pattern.compile("[{}\\[\\]();,.:]")))
                );
            }
            if ("sql".equals(lang)) {
                return Prism4j.grammar("sql",
                        Prism4j.token("comment", Prism4j.pattern(Pattern.compile("--.*|/\\*[\\s\\S]*?\\*/"))),
                        Prism4j.token("string", Prism4j.pattern(Pattern.compile("'(?:\\\\.|[^\\\\'])*'"), false, true)),
                        Prism4j.token("keyword", Prism4j.pattern(Pattern.compile("\\b(?:SELECT|FROM|WHERE|INSERT|INTO|VALUES|UPDATE|SET|DELETE|CREATE|TABLE|ALTER|DROP|JOIN|LEFT|RIGHT|INNER|ON|GROUP|BY|ORDER|LIMIT|AS|AND|OR|NOT|NULL|PRIMARY|KEY)\\b", Pattern.CASE_INSENSITIVE))),
                        Prism4j.token("number", Prism4j.pattern(Pattern.compile("\\b\\d+(?:\\.\\d+)?\\b"))),
                        Prism4j.token("punctuation", Prism4j.pattern(Pattern.compile("[();,.]")))
                );
            }
            if ("xml".equals(lang) || "html".equals(lang)) {
                return Prism4j.grammar("xml",
                        Prism4j.token("comment", Prism4j.pattern(Pattern.compile("<!--[\\s\\S]*?-->"))),
                        Prism4j.token("tag", Prism4j.pattern(Pattern.compile("</?\\w+(?:\\s+[^>]*)?/?>"))),
                        Prism4j.token("string", Prism4j.pattern(Pattern.compile("\"(?:\\\\.|[^\\\\\"])*\""), false, true))
                );
            }
            if ("bash".equals(lang) || "sh".equals(lang)) {
                return Prism4j.grammar("bash",
                        Prism4j.token("comment", Prism4j.pattern(Pattern.compile("#.*"))),
                        Prism4j.token("string", Prism4j.pattern(Pattern.compile("\"(?:\\\\.|[^\\\\\"])*\"|'[^']*'"), false, true)),
                        Prism4j.token("keyword", Prism4j.pattern(Pattern.compile("\\b(?:if|then|else|fi|for|in|do|done|while|case|esac|function|export|cd|echo|curl|git|npm|adb)\\b"))),
                        Prism4j.token("number", Prism4j.pattern(Pattern.compile("\\b\\d+\\b")))
                );
            }
            if (LANGUAGES.contains(lang)) {
                return Prism4j.grammar(lang,
                        Prism4j.token("comment", Prism4j.pattern(Pattern.compile("//.*|/\\*[\\s\\S]*?\\*/"))),
                        Prism4j.token("string", Prism4j.pattern(Pattern.compile("\"(?:\\\\.|[^\\\\\"])*\"|'(?:\\\\.|[^\\\\'])*'|`(?:\\\\.|[^\\\\`])*`"), false, true)),
                        Prism4j.token("keyword", Prism4j.pattern(Pattern.compile("\\b(?:abstract|async|await|boolean|break|byte|case|catch|char|class|const|continue|default|do|double|else|enum|extends|final|finally|float|for|function|if|implements|import|instanceof|int|interface|let|long|new|null|override|package|private|protected|public|return|short|static|super|switch|synchronized|this|throw|throws|try|var|void|volatile|while)\\b"))),
                        Prism4j.token("boolean", Prism4j.pattern(Pattern.compile("\\b(?:true|false)\\b"))),
                        Prism4j.token("number", Prism4j.pattern(Pattern.compile("\\b0x[\\da-f]+|\\b\\d+(?:\\.\\d+)?\\b", Pattern.CASE_INSENSITIVE))),
                        Prism4j.token("operator", Prism4j.pattern(Pattern.compile("[-+*/%=<>!&|^~?:]+"))),
                        Prism4j.token("punctuation", Prism4j.pattern(Pattern.compile("[{}\\[\\]();,.]")))
                );
            }
            return null;
        }
    }
}
