package dev.aether.deps;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Generic dependency graph resolver. The provider decides which version of a project is
 * compatible; this class handles cycles, duplicates, depth limits and install ordering.
 */
public final class DependencyResolver {

    public record Node(String projectId, String versionId) {
    }

    public record Requirement(String projectId, String versionId, boolean required, boolean incompatible) {
        public static Requirement required(String projectId, String versionId) {
            return new Requirement(projectId, versionId, true, false);
        }
    }

    public interface Provider {
        /** Best compatible node for a project, honouring a preferred version when compatible. */
        Optional<Node> resolve(String projectId, String preferredVersionId);

        /** Direct requirements of an already resolved node. */
        List<Requirement> requirements(Node node);
    }

    public record Result(List<Node> order, List<String> warnings, List<String> incompatible) {
        public boolean clean() {
            return warnings.isEmpty() && incompatible.isEmpty();
        }
    }

    public Result resolve(Node root, Provider provider) {
        return resolve(root, provider, 12);
    }

    public Result resolve(Node root, Provider provider, int maxDepth) {
        List<Node> order = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<String> incompatible = new ArrayList<>();
        Map<String, Node> resolved = new LinkedHashMap<>();
        Set<String> visiting = new LinkedHashSet<>();
        visit(root, provider, 0, maxDepth, resolved, visiting, order, warnings, incompatible);
        // Root must be installed last so dependencies exist first.
        order.removeIf(node -> node.projectId().equals(root.projectId()));
        order.add(root);
        return new Result(List.copyOf(order), List.copyOf(warnings), List.copyOf(incompatible));
    }

    private void visit(Node node, Provider provider, int depth, int maxDepth,
                       Map<String, Node> resolved, Set<String> visiting, List<Node> order,
                       List<String> warnings, List<String> incompatible) {
        if (depth > maxDepth) {
            warnings.add("Dependency chain deeper than " + maxDepth + " for " + node.projectId());
            return;
        }
        if (visiting.contains(node.projectId())) {
            warnings.add("Dependency cycle detected at " + node.projectId());
            return;
        }
        if (resolved.containsKey(node.projectId())) return;
        visiting.add(node.projectId());
        resolved.put(node.projectId(), node);
        for (Requirement requirement : provider.requirements(node)) {
            if (!requirement.required()) continue;
            if (requirement.incompatible()) {
                incompatible.add(requirement.projectId());
                continue;
            }
            Optional<Node> dependency = provider.resolve(requirement.projectId(), requirement.versionId());
            if (dependency.isEmpty()) {
                warnings.add("Missing required dependency: " + requirement.projectId());
                continue;
            }
            visit(dependency.get(), provider, depth + 1, maxDepth, resolved, visiting, order, warnings,
                    incompatible);
            order.add(dependency.get());
        }
        visiting.remove(node.projectId());
    }

    public boolean hasConflict(List<Node> existing, Node candidate) {
        Set<String> ids = new HashSet<>();
        for (Node node : existing) ids.add(node.projectId());
        return ids.contains(candidate.projectId());
    }
}
