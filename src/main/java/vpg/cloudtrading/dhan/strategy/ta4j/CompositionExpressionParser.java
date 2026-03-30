package vpg.cloudtrading.dhan.strategy.ta4j;

import java.util.Map;

import org.springframework.stereotype.Component;
import org.ta4j.core.Rule;
import org.ta4j.core.rules.NotRule;

/**
 * Parses entryComposition/exitComposition expression strings into composed ta4j Rule objects.
 *
 * Grammar (precedence: NOT > AND > OR):
 * <pre>
 *   expression := orExpr
 *   orExpr     := andExpr ("OR" andExpr)*
 *   andExpr    := notExpr ("AND" notExpr)*
 *   notExpr    := "NOT" notExpr | primary
 *   primary    := "(" expression ")" | ruleId
 *   ruleId     := [a-zA-Z_][a-zA-Z0-9_]*
 * </pre>
 */
@Component
public class CompositionExpressionParser {

    /**
     * Parses a composition expression and returns a composed ta4j Rule.
     *
     * @param expression the composition expression string (e.g., "rule_a AND rule_b OR NOT rule_c")
     * @param ruleMap    map of rule IDs to their instantiated ta4j Rule objects
     * @return the composed ta4j Rule
     * @throws CompositionParseException if the expression is invalid
     */
    public Rule parse(String expression, Map<String, Rule> ruleMap) {
        if (expression == null || expression.isBlank()) {
            throw new CompositionParseException("Composition expression cannot be empty");
        }
        Lexer lexer = new Lexer(expression.trim());
        Rule result = parseOrExpr(lexer, ruleMap);

        if (lexer.hasMore()) {
            throw new CompositionParseException(
                "Unexpected token '" + lexer.peekToken() + "' at position " + lexer.position()
                    + " in expression: " + expression);
        }
        return result;
    }

    private Rule parseOrExpr(Lexer lexer, Map<String, Rule> ruleMap) {
        Rule left = parseAndExpr(lexer, ruleMap);
        while (lexer.matchKeyword("OR")) {
            Rule right = parseAndExpr(lexer, ruleMap);
            left = left.or(right);
        }
        return left;
    }

    private Rule parseAndExpr(Lexer lexer, Map<String, Rule> ruleMap) {
        Rule left = parseNotExpr(lexer, ruleMap);
        while (lexer.matchKeyword("AND")) {
            Rule right = parseNotExpr(lexer, ruleMap);
            left = left.and(right);
        }
        return left;
    }

    private Rule parseNotExpr(Lexer lexer, Map<String, Rule> ruleMap) {
        if (lexer.matchKeyword("NOT")) {
            Rule inner = parseNotExpr(lexer, ruleMap);
            return new NotRule(inner);
        }
        return parsePrimary(lexer, ruleMap);
    }

    private Rule parsePrimary(Lexer lexer, Map<String, Rule> ruleMap) {
        if (lexer.matchChar('(')) {
            Rule inner = parseOrExpr(lexer, ruleMap);
            if (!lexer.matchChar(')')) {
                throw new CompositionParseException(
                    "Missing closing parenthesis at position " + lexer.position());
            }
            return inner;
        }

        String ruleId = lexer.readIdentifier();
        if (ruleId == null) {
            String context = lexer.hasMore()
                ? "'" + lexer.peekToken() + "'"
                : "end of expression";
            throw new CompositionParseException(
                "Expected rule ID or '(' at position " + lexer.position()
                    + ", found " + context);
        }

        Rule rule = ruleMap.get(ruleId);
        if (rule == null) {
            throw new CompositionParseException(
                "Undefined rule ID '" + ruleId + "' in composition expression");
        }
        return rule;
    }

    // --- Inner Lexer ---

    /**
     * Simple lexer that tokenizes the expression string, skipping whitespace.
     * Recognizes: identifiers (rule IDs and keywords), parentheses.
     */
    static class Lexer {
        private final String input;
        private int pos;

        Lexer(String input) {
            this.input = input;
            this.pos = 0;
        }

        void skipWhitespace() {
            while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) {
                pos++;
            }
        }

        boolean hasMore() {
            skipWhitespace();
            return pos < input.length();
        }

        int position() {
            return pos;
        }

        /**
         * Peeks at the next token without consuming it (for error messages).
         */
        String peekToken() {
            skipWhitespace();
            if (pos >= input.length()) return null;

            char c = input.charAt(pos);
            if (c == '(' || c == ')') return String.valueOf(c);

            if (isIdentifierStart(c)) {
                int start = pos;
                int tempPos = pos;
                while (tempPos < input.length() && isIdentifierPart(input.charAt(tempPos))) {
                    tempPos++;
                }
                return input.substring(start, tempPos);
            }
            return String.valueOf(c);
        }

        /**
         * Matches a keyword (AND, OR, NOT) at the current position.
         * Only matches if the keyword is followed by a non-identifier character (word boundary).
         */
        boolean matchKeyword(String keyword) {
            skipWhitespace();
            if (pos + keyword.length() > input.length()) return false;

            String candidate = input.substring(pos, pos + keyword.length());
            if (!candidate.equals(keyword)) return false;

            // Ensure word boundary — keyword must not be part of a longer identifier
            int afterKeyword = pos + keyword.length();
            if (afterKeyword < input.length() && isIdentifierPart(input.charAt(afterKeyword))) {
                return false;
            }

            pos += keyword.length();
            return true;
        }

        boolean matchChar(char c) {
            skipWhitespace();
            if (pos < input.length() && input.charAt(pos) == c) {
                pos++;
                return true;
            }
            return false;
        }

        /**
         * Reads an identifier (rule ID): [a-zA-Z_][a-zA-Z0-9_]*
         * Returns null if no identifier at current position.
         */
        String readIdentifier() {
            skipWhitespace();
            if (pos >= input.length() || !isIdentifierStart(input.charAt(pos))) {
                return null;
            }
            int start = pos;
            while (pos < input.length() && isIdentifierPart(input.charAt(pos))) {
                pos++;
            }
            return input.substring(start, pos);
        }

        private boolean isIdentifierStart(char c) {
            return Character.isLetter(c) || c == '_';
        }

        private boolean isIdentifierPart(char c) {
            return Character.isLetterOrDigit(c) || c == '_';
        }
    }
}
