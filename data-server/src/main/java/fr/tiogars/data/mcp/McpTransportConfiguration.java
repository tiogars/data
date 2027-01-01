package fr.tiogars.data.mcp;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import fr.tiogars.data.mcp.McpAccessService.Agent;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessServerHandler;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCNotification;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCRequest;
import io.modelcontextprotocol.spec.McpSchema.JSONRPCResponse;
import io.modelcontextprotocol.spec.McpSchema.JsonSchema;
import io.modelcontextprotocol.spec.McpSchema.ListToolsResult;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import reactor.core.publisher.Mono;

/** Transport Streamable HTTP sans session et catalogue filtre par client. */
@Configuration(proxyBeanMethods = false)
class McpTransportConfiguration {
    static final String PATH = "/mcp";
    static final String AGENT = McpTransportConfiguration.class.getName() + ".agent";
    private static final int MAX_REQUEST_BYTES = 16 * 1024;

    @Bean
    WebMvcStatelessServerTransport mcpTransport() {
        return WebMvcStatelessServerTransport.builder()
            .messageEndpoint(PATH)
            .maxRequestSize(MAX_REQUEST_BYTES)
            .jsonMapper(McpJsonDefaults.getMapper())
            .contextExtractor(request -> request.attribute(AGENT)
                .map(agent -> McpTransportContext.create(Map.of(AGENT, agent))).orElse(McpTransportContext.EMPTY))
            .build();
    }

    @Bean
    RouterFunction<ServerResponse> mcpRouter(WebMvcStatelessServerTransport transport, McpStatelessSyncServer server) {
        return transport.getRouterFunction();
    }

    @Bean(destroyMethod = "close")
    McpStatelessSyncServer mcpServer(WebMvcStatelessServerTransport transport, McpProposalService proposals) {
        var server = McpServer.sync(new FilteredToolsTransport(transport))
            .serverInfo("data-mcp", "1.0.0")
            .instructions("Depose des propositions ; une decision humaine est necessaire avant toute creation.")
            .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
            .validateToolInputs(true)
            .jsonMapper(McpJsonDefaults.getMapper());
        for (McpTool tool : McpTool.values()) {
            server.toolCall(tool(tool), (context, request) -> {
                if (!(context.get(AGENT) instanceof Agent agent) || !agent.tools().contains(tool)) {
                    return error("Outil MCP non autorise.");
                }
                try {
                    var receipt = proposals.submit(agent, tool, request.arguments());
                    return CallToolResult.builder()
                        .structuredContent(Map.of("id", receipt.id().toString(), "status", receipt.status().name()))
                        .addTextContent("Proposition " + receipt.id() + " : " + receipt.status())
                        .build();
                } catch (ResponseStatusException exception) {
                    return error(exception.getReason());
                } catch (IllegalArgumentException exception) {
                    return error(exception.getMessage());
                }
            });
        }
        return server.build();
    }

    private static Tool tool(McpTool tool) {
        var key = text(100);
        return switch (tool) {
            case PROPOSE_GTIN -> schema(tool, "Proposer la creation d'un GTIN.",
                Map.of("requestKey", key, "code", text(255), "description", text(255)), List.of("requestKey", "code"));
            case PROPOSE_BRICK -> schema(tool, "Proposer la creation d'une brique (sans image).",
                Map.of("requestKey", key, "number", text(255), "title", text(255), "tags",
                    Map.of("type", "array", "maxItems", 30, "items", text(100))),
                List.of("requestKey", "number", "title"));
            case PROPOSE_BRAND -> schema(tool, "Proposer la creation d'une marque.",
                Map.of("requestKey", key, "name", text(255), "description", text(255)), List.of("requestKey", "name"));
        };
    }

    private static Tool schema(McpTool tool, String description, Map<String, Object> fields, List<String> required) {
        return Tool.builder().name(tool.toolName()).description(description + " Reutiliser requestKey en cas de retry.")
            .inputSchema(new JsonSchema("object", fields, required, false, null, null)).build();
    }

    private static Map<String, Object> text(int max) {
        return Map.of("type", "string", "minLength", 1, "maxLength", max);
    }

    private static CallToolResult error(String message) {
        return CallToolResult.builder().isError(true).addTextContent(message).build();
    }

    private record FilteredToolsTransport(WebMvcStatelessServerTransport delegate) implements McpStatelessServerTransport {
        @Override
        public void setMcpHandler(McpStatelessServerHandler handler) {
            delegate.setMcpHandler(new McpStatelessServerHandler() {
                @Override
                public Mono<JSONRPCResponse> handleRequest(McpTransportContext context, JSONRPCRequest request) {
                    return handler.handleRequest(context, request).map(response -> {
                        if (!(response.result() instanceof ListToolsResult result)) {
                            return response;
                        }
                        Set<McpTool> permitted = context.get(AGENT) instanceof Agent agent ? agent.tools() : Set.of();
                        var visible = result.tools().stream()
                            .filter(tool -> permitted.stream().anyMatch(permission -> permission.toolName().equals(tool.name())))
                            .toList();
                        return JSONRPCResponse.result(response.id(), new ListToolsResult(visible, result.nextCursor(), result.meta()));
                    });
                }

                @Override
                public Mono<Void> handleNotification(McpTransportContext context, JSONRPCNotification notification) {
                    return handler.handleNotification(context, notification);
                }
            });
        }

        @Override
        public Mono<Void> closeGracefully() {
            return delegate.closeGracefully();
        }

        @Override
        public List<String> protocolVersions() {
            return delegate.protocolVersions();
        }
    }
}
