export interface DependencyOrder {
  evaluationOrder: string[];
  cycleNodes: Set<string>;
}

/**
 * Directed acyclic graph using Kahn's topological sort to determine evaluation
 * order and isolate cycles without recursion.
 */
export class DependencyGraph {
  private readonly dependencies = new Map<string, Set<string>>();

  addNode(nodeId: string): void {
    if (!this.dependencies.has(nodeId)) {
      this.dependencies.set(nodeId, new Set());
    }
  }

  addDependency(nodeId: string, dependsOn: string): void {
    let deps = this.dependencies.get(nodeId);
    if (!deps) {
      deps = new Set();
      this.dependencies.set(nodeId, deps);
    }
    deps.add(dependsOn);
  }

  sort(): DependencyOrder {
    const inDegree = new Map<string, number>();
    const dependents = new Map<string, string[]>();
    for (const node of this.dependencies.keys()) {
      inDegree.set(node, 0);
      dependents.set(node, []);
    }
    for (const [node, deps] of this.dependencies.entries()) {
      for (const dep of deps) {
        if (this.dependencies.has(dep)) {
          inDegree.set(node, (inDegree.get(node) ?? 0) + 1);
          dependents.get(dep)?.push(node);
        }
      }
    }
    const queue: string[] = [];
    for (const [node, deg] of inDegree.entries()) {
      if (deg === 0) {
        queue.push(node);
      }
    }
    const ordered: string[] = [];
    let head = 0;
    while (head < queue.length) {
      const current = queue[head++];
      ordered.push(current);
      for (const dependent of dependents.get(current) ?? []) {
        const next = (inDegree.get(dependent) ?? 0) - 1;
        inDegree.set(dependent, next);
        if (next === 0) {
          queue.push(dependent);
        }
      }
    }
    const cycleNodes = new Set<string>();
    if (ordered.length < this.dependencies.size) {
      const visited = new Set(ordered);
      for (const node of this.dependencies.keys()) {
        if (!visited.has(node)) {
          cycleNodes.add(node);
        }
      }
    }
    return { evaluationOrder: ordered, cycleNodes };
  }
}
