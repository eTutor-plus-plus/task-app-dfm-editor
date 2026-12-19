package at.jku.dke.dfm.editor.api;

import at.jku.dke.dfm.core.parser.DfmParseException;
import at.jku.dke.dfm.core.parser.DfmParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DfmGraphMapperTest {
    @Test
    void mapsFactDimensionsAndHierarchyConnectionsToGraph() {
        var elements = new DfmParser().parse("""
            fact Sales { Revenue; {descriptive} Salesperson; };
            dimension Day { Day = Month -> Year; Day - Week -> Year; };
            Sales - Day;
            """);

        var graph = new DfmGraphMapper().map(elements);

        assertEquals(6, graph.nodes().size());
        assertEquals(6, graph.edges().size());
        assertFalse(graph.nodes().stream().anyMatch(node -> node.type() == DfmGraphDto.NodeType.DIMENSION));
        assertTrue(hasEdge(graph, "Sales", "Day"));
        assertTrue(graph.edges().stream().anyMatch(edge -> edge.connectionType().equals("MULTIPLE")));
        assertTrue(graph.edges().stream().anyMatch(edge -> edge.connectionType().equals("CONVERGENCE")));
        assertTrue(graph.nodes().stream().anyMatch(node -> node.type() == DfmGraphDto.NodeType.FACT
            && node.details().contains("Revenue")));
        assertTrue(graph.nodes().stream().anyMatch(node -> node.label().equals("Salesperson")
            && node.type() == DfmGraphDto.NodeType.DESCRIPTIVE));
    }

    @Test
    void reusesSharedLevelsAcrossHierarchies() {
        var elements = new DfmParser().parse("""
            fact Sales { Revenue; };
            dimension Product { product - category; product - brand; };
            Sales - Product;
            """);

        var graph = new DfmGraphMapper().map(elements);

        assertEquals(1, graph.nodes().stream().filter(node -> node.label().equals("product")).count());
        assertEquals(4, graph.nodes().size());
        assertEquals(3, graph.edges().size());
    }

    @Test
    void ignoresLineComments() {
        var elements = new DfmParser().parse("""
            // sales model
            fact Sales { Revenue; }; // measure
            dimension Product { product - category; };
            Sales - Product; // connection
            // dimension Other { other; };
            """);

        var graph = new DfmGraphMapper().map(elements);

        assertEquals(1, graph.nodes().stream().filter(node -> node.type() == DfmGraphDto.NodeType.FACT).count());
        assertEquals(2, graph.edges().size());
        assertFalse(graph.nodes().stream().anyMatch(node -> node.label().equals("other")));
    }

    @Test
    void mapsConnectionLabelsToEdges() {
        var elements = new DfmParser().parse("""
            fact Sales { Revenue; };
            dimension Customer { customer -[customercity]- city; };
            Sales - Customer;
            """);

        var graph = new DfmGraphMapper().map(elements);

        assertTrue(graph.edges().stream().anyMatch(edge -> "customercity".equals(edge.label())));
        assertEquals(1, graph.edges().stream().filter(edge -> edge.label() != null).count());
    }

    @Test
    void mapsFactDimensionConnectionLabelToEdgeFromFact() {
        var elements = new DfmParser().parse("""
            fact Sales { Revenue; };
            dimension day { day - month; };
            Sales -[soldat]- day;
            """);

        var graph = new DfmGraphMapper().map(elements);

        var labeled = graph.edges().stream().filter(edge -> edge.label() != null).toList();
        assertEquals(1, labeled.size());
        assertEquals("soldat", labeled.get(0).label());
        assertTrue(hasEdge(graph, "Sales", "day"));
    }

    @Test
    void mapsParallelFactConnectionsWithTheirOwnProperties() {
        var graph = new DfmGraphMapper().map(new DfmParser().parse("""
            fact Invoice { quantity; };
            dimension Customer { customer - city; };
            Invoice (-[shipping]-) Customer;
            Invoice =[billing]= Customer;
            """));
        var shipping = graph.edges().stream().filter(edge -> "shipping".equals(edge.label())).findFirst().orElseThrow();
        var billing = graph.edges().stream().filter(edge -> "billing".equals(edge.label())).findFirst().orElseThrow();
        assertEquals(shipping.source(), billing.source());
        assertEquals(shipping.target(), billing.target());
        assertTrue(shipping.optional());
        assertEquals("SIMPLE", shipping.connectionType());
        assertFalse(billing.optional());
        assertEquals("MULTIPLE", billing.connectionType());
        assertEquals(1, graph.nodes().stream().filter(node -> "customer".equals(node.label())).count());
    }

    @Test
    void rejectsAChainThatDoesNotStartWithTheDimensionName() {
        var exception = assertThrows(DfmParseException.class, () -> new DfmParser().parse("""
            fact Sales { Revenue; };
            dimension Product { product - category; brand - label; };
            Sales - Product;
            """));

        assertEquals(1, exception.getErrors().size());
        assertTrue(exception.getErrors().get(0).message().contains("must start with the level 'Product'"),
            exception.getMessage());
        assertEquals(2, exception.getErrors().get(0).line());
    }

    @Test
    void keepsSameNamedLevelsSeparateBetweenDimensions() {
        var elements = new DfmParser().parse("""
            fact Purchase { quantity; };
            dimension paymentDateTime { paymentDateTime - day - month - year; };
            dimension PurchaseDateTime {
                purchaseDateTime - day - month -> year;
                purchaseDateTime - day - calendarWeek -> year;
            };
            Purchase - paymentDateTime;
            Purchase - PurchaseDateTime;
            """);

        var graph = new DfmGraphMapper().map(elements);
        var monthToYear = graph.edges().stream()
            .filter(edge -> "month".equals(label(graph, edge.source()))
                && "year".equals(label(graph, edge.target())))
            .toList();

        assertEquals(2, graph.nodes().stream().filter(node -> node.label().equals("month")).count());
        assertEquals(2, graph.nodes().stream().filter(node -> node.label().equals("year")).count());
        assertEquals(2, monthToYear.size());
        assertTrue(monthToYear.stream().anyMatch(edge -> edge.connectionType().equals("SIMPLE")));
        assertTrue(monthToYear.stream().anyMatch(edge -> edge.connectionType().equals("CONVERGENCE")));
    }

    @Test
    void mapsRecursiveHierarchyToSelfLoopWithRole() {
        var elements = new DfmParser().parse("""
            fact Sales { profit; };
            dimension SalesRepresentative { salesRepresentative -[supervisor]-> salesRepresentative; };
            Sales - SalesRepresentative;
            """);

        var graph = new DfmGraphMapper().map(elements);

        assertEquals(2, graph.nodes().size());
        assertEquals(2, graph.edges().size());
        var loop = graph.edges().stream().filter(edge -> "supervisor".equals(edge.label())).findFirst().orElseThrow();
        assertEquals(loop.source(), loop.target());
        assertEquals("CONVERGENCE", loop.connectionType());
    }

    @Test
    void mapsRecursiveHierarchyWithoutRoleToUnlabeledSelfLoop() {
        var elements = new DfmParser().parse("""
            fact Sales { profit; };
            dimension SalesRepresentative { salesRepresentative -> salesRepresentative; };
            Sales - SalesRepresentative;
            """);

        var graph = new DfmGraphMapper().map(elements);

        assertEquals(2, graph.edges().size());
        var loop = graph.edges().stream().filter(edge -> edge.source().equals(edge.target())).findFirst().orElseThrow();
        assertNull(loop.label());
        assertEquals("CONVERGENCE", loop.connectionType());
    }

    @Test
    void mapsSharedAndCrossHierarchiesToTypedNodes() {
        var elements = new DfmParser().parse("""
            fact Sales { profit; };
            hierarchy VAT { VAT - vatClass; };
            hierarchy city { city - country - {cross} VAT; };
            dimension city { {shared} city; };
            dimension customer { customer -[customerCity]- {shared} city; };
            dimension product { product - category - {cross} VAT; };
            Sales -[storeCity]- city;
            Sales - customer;
            Sales - product;
            """);

        var graph = new DfmGraphMapper().map(elements);

        assertEquals(DfmGraphDto.NodeType.SHARED, nodeType(graph, "city"));
        assertEquals(DfmGraphDto.NodeType.CROSS, nodeType(graph, "VAT"));
        assertEquals(DfmGraphDto.NodeType.LEVEL, nodeType(graph, "country"));
        assertEquals(1, graph.nodes().stream().filter(node -> node.label().equals("VAT")).count());
        assertTrue(hasEdge(graph, "Sales", "city"));
        assertTrue(hasEdge(graph, "customer", "city"));
        assertTrue(hasEdge(graph, "country", "VAT"));
        assertTrue(hasEdge(graph, "category", "VAT"));
        assertTrue(graph.edges().stream().anyMatch(edge -> "storeCity".equals(edge.label())));
    }

    @Test
    void rejectsASecondFact() {
        var exception = assertThrows(DfmParseException.class,
            () -> new DfmParser().parse("fact Sales { profit; };\nfact Purchase { quantity; };"));

        assertTrue(exception.getMessage().contains("only have one fact"), exception.getMessage());
        assertEquals(2, exception.getErrors().get(0).line());
    }

    @Test
    void rejectsSharedHierarchyWithASingleIncomingConnection() {
        var parser = new DfmParser();

        var exception = assertThrows(DfmParseException.class, () -> parser.parse("""
            fact Sales { profit; };
            hierarchy city { city - country; };
            dimension city { {shared} city; };
            Sales - city;
            """));

        assertTrue(exception.getMessage().contains("only one connection"), exception.getMessage());
    }

    private static DfmGraphDto.NodeType nodeType(DfmGraphDto graph, String label) {
        return graph.nodes().stream().filter(node -> node.label().equals(label)).findFirst().orElseThrow().type();
    }

    private static boolean hasEdge(DfmGraphDto graph, String sourceLabel, String targetLabel) {
        return graph.edges().stream().anyMatch(edge ->
            sourceLabel.equals(label(graph, edge.source())) && targetLabel.equals(label(graph, edge.target())));
    }

    private static String label(DfmGraphDto graph, String id) {
        return graph.nodes().stream()
            .filter(node -> node.id().equals(id))
            .map(DfmGraphDto.Node::label)
            .findFirst()
            .orElse(null);
    }
}
