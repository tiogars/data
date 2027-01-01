package fr.tiogars.data.mcp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

import fr.tiogars.data.common.exceptions.DataNotFoundException;
import fr.tiogars.data.mcp.McpAccessService.Agent;
import fr.tiogars.data.mcp.McpRecordService.Operation;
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
import io.modelcontextprotocol.spec.McpSchema.ToolAnnotations;
import io.modelcontextprotocol.spec.McpStatelessServerTransport;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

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
    McpStatelessSyncServer mcpServer(WebMvcStatelessServerTransport transport, McpRecordService records,
        ObjectMapper mapper) {
        var server = McpServer.sync(new FilteredToolsTransport(transport))
            .serverInfo("data-mcp", "2.0.0")
            .instructions("Les mutations sont appliquees directement. La suppression cible un seul enregistrement par identifiant.")
            .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
            .validateToolInputs(true)
            .jsonMapper(McpJsonDefaults.getMapper());
        for (McpTool domain : McpTool.values()) {
            for (Operation operation : Operation.values()) {
                server.toolCall(tool(domain, operation), (context, request) -> {
                    if (!(context.get(AGENT) instanceof Agent agent) || !agent.tools().contains(domain)) {
                        return error("Outil MCP non autorise.");
                    }
                    try {
                        var result = records.execute(agent, domain, operation, request.arguments());
                        return CallToolResult.builder()
                            .structuredContent(Map.of("result", result))
                            .addTextContent(mapper.writeValueAsString(result))
                            .build();
                    } catch (ResponseStatusException exception) {
                        return error(exception.getReason());
                    } catch (IllegalArgumentException | DataNotFoundException exception) {
                        return error(exception.getMessage());
                    }
                });
            }
        }
        return server.build();
    }

    private static Tool tool(McpTool domain, Operation operation) {
        Map<String, Object> fields = new HashMap<>();
        List<String> required = new ArrayList<>();
        if (operation == Operation.GET || operation == Operation.DELETE || operation == Operation.UPDATE) {
            fields.put("id", text(100));
            required.add("id");
        }
        if (operation == Operation.SEARCH) {
            fields.put("query", text(255));
            fields.put("page", Map.of("type", "integer", "minimum", 0, "maximum", 1000));
            fields.put("size", Map.of("type", "integer", "minimum", 1, "maximum", 50));
        }
        if (operation == Operation.CREATE || operation == Operation.UPDATE) {
            switch (domain) {
                case GTIN -> required.add("code");
                case BRAND -> required.add("name");
                case BRICK -> required.addAll(List.of("number", "title"));
            }
            required.forEach(field -> fields.putIfAbsent(field, text(255)));
            if (domain == McpTool.BRICK) {
                fields.put("tags", Map.of("type", "array", "maxItems", 30, "items", text(100)));
                fields.put("image", Map.of("type", "string", "maxLength", 2048,
                    "description", "URL de l'image ; vide pour la supprimer, omise pour la conserver lors d'une modification."));
            } else {
                fields.put("description", text(255));
            }
        }
        String description = switch (operation) {
            case CREATE -> "Creer directement un enregistrement";
            case GET -> "Lire un enregistrement par identifiant";
            case UPDATE -> "Remplacer les champs textuels d'un enregistrement par identifiant";
            case DELETE -> "Supprimer definitivement un seul enregistrement par identifiant";
            case SEARCH -> "Rechercher des enregistrements (page a partir de 0, 20 resultats par defaut)";
        };
        boolean readOnly = operation == Operation.GET || operation == Operation.SEARCH;
        return Tool.builder().name(operation.name().toLowerCase(Locale.ROOT) + "_" + suffix(domain))
            .description(description + " (" + domain.name() + ").")
            .annotations(ToolAnnotations.builder()
                .readOnlyHint(readOnly)
                .destructiveHint(operation == Operation.DELETE || operation == Operation.UPDATE)
                .openWorldHint(false)
                .build())
            .inputSchema(new JsonSchema("object", fields, required, false, null, null)).build();
    }

    private static String suffix(McpTool domain) {
        return domain.name().toLowerCase(Locale.ROOT);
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
                            .filter(tool -> permitted.stream()
                                .anyMatch(permission -> tool.name().endsWith("_" + suffix(permission))))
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
