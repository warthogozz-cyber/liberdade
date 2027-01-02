package br.com.liberdadefamilia.builder.domain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Directed acyclic graph of board nodes ({@code var:<slug>}, {@code col:<table>.<col>}, {@code sum:<slug>}) using
 * Kahn's topological sort to determine evaluation order and isolate cycles without recursion.
 */
public final class DependencyGraph {

    public record Order(List<String> evaluationOrder, Set<String> cycleNodes) {}

    private final Map<String, Set<String>> dependencies = new LinkedHashMap<>();

    public void addNode(String nodeId) {
        dependencies.computeIfAbsent(nodeId, k -> new LinkedHashSet<>());
    }

    public void addDependency(String nodeId, String dependsOn) {
        dependencies.computeIfAbsent(nodeId, k -> new LinkedHashSet<>()).add(dependsOn);
    }

    public Order sort() {
        Map<String, Integer> inDegree = new LinkedHashMap<>();
        Map<String, List<String>> dependents = new LinkedHashMap<>();
        for (String node : dependencies.keySet()) {
            inDegree.put(node, 0);
            dependents.put(node, new ArrayList<>());
        }
        for (Map.Entry<String, Set<String>> entry : dependencies.entrySet()) {
            String node = entry.getKey();
            for (String dep : entry.getValue()) {
                if (dependencies.containsKey(dep)) {
                    inDegree.put(node, inDegree.get(node) + 1);
                    dependents.get(dep).add(node);
                }
            }
        }
        Deque<String> queue = new ArrayDeque<>();
        for (Map.Entry<String, Integer> entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                queue.add(entry.getKey());
            }
        }
        List<String> ordered = new ArrayList<>(dependencies.size());
        while (!queue.isEmpty()) {
            String current = queue.poll();
            ordered.add(current);
            for (String dependent : dependents.get(current)) {
                int next = inDegree.get(dependent) - 1;
                inDegree.put(dependent, next);
                if (next == 0) {
                    queue.add(dependent);
                }
            }
        }
        Set<String> cycleNodes = new LinkedHashSet<>();
        if (ordered.size() < dependencies.size()) {
            Set<String> visited = new LinkedHashSet<>(ordered);
            for (String node : dependencies.keySet()) {
                if (!visited.contains(node)) {
                    cycleNodes.add(node);
                }
            }
        }
        return new Order(Collections.unmodifiableList(ordered), Collections.unmodifiableSet(cycleNodes));
    }
}
