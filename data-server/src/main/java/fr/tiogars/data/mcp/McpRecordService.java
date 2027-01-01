package fr.tiogars.data.mcp;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.tiogars.data.games.BrickRecords;
import fr.tiogars.data.mcp.McpAccessService.Agent;
import fr.tiogars.data.products.ProductRecords;

@Service
class McpRecordService {
    private static final Logger LOG = LoggerFactory.getLogger(McpRecordService.class);
    private final McpAccessService access;
    private final ProductRecords products;
    private final BrickRecords bricks;

    McpRecordService(McpAccessService access, ProductRecords products, BrickRecords bricks) {
        this.access = access;
        this.products = products;
        this.bricks = bricks;
    }

    @Transactional
    public Object execute(Agent agent, McpTool domain, Operation operation, Map<String, Object> values) {
        access.requireTool(agent, domain);
        Arguments args = new Arguments(values);
        Object result = switch (domain) {
            case GTIN -> switch (operation) {
                case CREATE -> products.createGtin(args.text("code"), args.text("description"));
                case GET -> products.getGtin(args.text("id"));
                case UPDATE -> products.updateGtin(args.text("id"), args.text("code"), args.text("description"));
                case DELETE -> {
                    products.deleteGtin(args.text("id"));
                    yield Map.of("id", args.text("id"), "deleted", true);
                }
                case SEARCH -> products.searchGtins(args.page(), args.size(), args.text("query"));
            };
            case BRICK -> switch (operation) {
                case CREATE -> bricks.create(args.text("number"), args.text("title"), args.tags(), args.text("image"));
                case GET -> bricks.get(args.text("id"));
                case UPDATE -> bricks.update(args.text("id"), args.text("number"), args.text("title"), args.tags(), args.text("image"));
                case DELETE -> {
                    bricks.delete(args.text("id"));
                    yield Map.of("id", args.text("id"), "deleted", true);
                }
                case SEARCH -> bricks.search(args.page(), args.size(), args.text("query"));
            };
            case BRAND -> switch (operation) {
                case CREATE -> products.createBrand(args.text("name"), args.text("description"));
                case GET -> products.getBrand(args.text("id"));
                case UPDATE -> products.updateBrand(args.text("id"), args.text("name"), args.text("description"));
                case DELETE -> {
                    products.deleteBrand(args.text("id"));
                    yield Map.of("id", args.text("id"), "deleted", true);
                }
                case SEARCH -> products.searchBrands(args.page(), args.size(), args.text("query"));
            };
        };
        LOG.info("MCP record operation client={} domain={} operation={}", agent.clientId(), domain, operation);
        return result;
    }

    enum Operation {CREATE, GET, UPDATE, DELETE, SEARCH}

    private record Arguments(Map<String, Object> values) {
        String text(String field) {
            return (String) values.get(field);
        }

        int page() {
            return values.get("page") instanceof Number page ? page.intValue() : 0;
        }

        int size() {
            return values.get("size") instanceof Number size ? size.intValue() : 20;
        }

        List<String> tags() {
            return values.get("tags") instanceof List<?> tags ? tags.stream().map(String.class::cast).toList() : null;
        }
    }
}
