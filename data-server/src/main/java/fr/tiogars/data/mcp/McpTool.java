package fr.tiogars.data.mcp;

/** Liste fermee des outils d'alimentation accessibles aux agents. */
public enum McpTool {
    PROPOSE_GTIN,
    PROPOSE_BRICK,
    PROPOSE_BRAND;

    String toolName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
