package org.example.backendtest.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Breadth-first search over an int-indexed borders graph. BFS yields the
 * fewest border crossings in O(V + E); the implementation uses primitive
 * arrays for the queue and the visited/predecessor markers, so no string
 * hashing or autoboxing happens on the hot path.
 *
 * When {@code routing.cache.enabled} is true (default), the full BFS tree
 * for each origin is memoized — subsequent requests with the same origin
 * skip BFS entirely and only walk the cached predecessor array to
 * reconstruct the path. Cache size is bounded by {@code V} entries of
 * {@code V}-sized int arrays.
 */
@Service
public class RoutingService {

    private static final int UNVISITED = -1;

    private final CountryService countryService;
    private final boolean cacheEnabled;
    private final ConcurrentMap<Integer, int[]> bfsTreeByOrigin;

    public RoutingService(CountryService countryService,
                          @Value("${routing.cache.enabled:true}") boolean cacheEnabled) {
        this.countryService = countryService;
        this.cacheEnabled = cacheEnabled;
        this.bfsTreeByOrigin = cacheEnabled ? new ConcurrentHashMap<>() : null;
    }

    public Optional<List<String>> findRoute(String origin, String destination) {
        if (origin == null || destination == null) {
            return Optional.empty();
        }
        int originIdx = countryService.indexOf(origin);
        int destinationIdx = countryService.indexOf(destination);
        if (originIdx < 0 || destinationIdx < 0) {
            return Optional.empty();
        }
        if (originIdx == destinationIdx) {
            return Optional.of(List.of(countryService.code(originIdx)));
        }

        int[] predecessor = cacheEnabled
                ? bfsTreeByOrigin.computeIfAbsent(originIdx, this::computeBfsTree)
                : computeBfsTree(originIdx);

        if (predecessor[destinationIdx] == UNVISITED) {
            return Optional.empty();
        }
        return Optional.of(reconstructPath(predecessor, originIdx, destinationIdx));
    }

    /**
     * Runs a full BFS from {@code originIdx} and returns the predecessor array
     * for every reachable node. {@code predecessor[node] == UNVISITED} means
     * the node is unreachable from this origin; {@code predecessor[originIdx]}
     * is a self-sentinel that terminates path reconstruction without affecting it.
     */
    private int[] computeBfsTree(int originIdx) {
        int n = countryService.size();
        int[] predecessor = new int[n];
        Arrays.fill(predecessor, UNVISITED);
        predecessor[originIdx] = originIdx;

        int[] queue = new int[n];
        int head = 0;
        int tail = 0;
        queue[tail++] = originIdx;

        while (head < tail) {
            int current = queue[head++];
            for (int neighbour : countryService.neighbours(current)) {
                if (predecessor[neighbour] != UNVISITED) {
                    continue;
                }
                predecessor[neighbour] = current;
                queue[tail++] = neighbour;
            }
        }
        return predecessor;
    }

    private List<String> reconstructPath(int[] predecessor, int originIdx, int destinationIdx) {
        int length = 1;
        for (int node = destinationIdx; node != originIdx; node = predecessor[node]) {
            length++;
        }
        String[] path = new String[length];
        int writeAt = length - 1;
        for (int node = destinationIdx; node != originIdx; node = predecessor[node]) {
            path[writeAt--] = countryService.code(node);
        }
        path[0] = countryService.code(originIdx);
        return List.of(path);
    }
}
