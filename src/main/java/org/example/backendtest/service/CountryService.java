package org.example.backendtest.service;

import org.example.backendtest.model.Country;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Indexes country data into a compact integer-keyed adjacency representation.
 * Each known cca3 is mapped to a dense index (0..n-1) at construction time;
 * graph traversal then operates on primitives — no string hashing on the hot
 * path, no boxing for queue/visited/predecessor.
 *
 * Borders that reference an unknown cca3 are skipped — in the mledoze dataset
 * this never happens, but the index stays self-consistent if the input has gaps.
 */
public class CountryService {

    private final String[] codes;                    // index -> cca3
    private final Map<String, Integer> indexByCode;  // cca3 -> index
    private final int[][] adjacency;                 // index -> neighbour indices

    public CountryService(List<Country> countries) {
        Objects.requireNonNull(countries, "countries");

        Map<String, Integer> idx = HashMap.newHashMap(countries.size());
        List<Country> kept = new ArrayList<>(countries.size());
        for (Country country : countries) {
            if (country.cca3() == null) {
                continue;
            }
            if (idx.putIfAbsent(country.cca3(), idx.size()) == null) {
                kept.add(country);
            }
        }

        int n = idx.size();
        String[] codeByIndex = new String[n];
        for (Map.Entry<String, Integer> entry : idx.entrySet()) {
            codeByIndex[entry.getValue()] = entry.getKey();
        }

        int[][] adj = new int[n][];
        for (Country country : kept) {
            int from = idx.get(country.cca3());
            List<String> borders = country.borders();
            if (borders == null || borders.isEmpty()) {
                adj[from] = new int[0];
                continue;
            }
            int[] neighbours = new int[borders.size()];
            int written = 0;
            for (String border : borders) {
                Integer to = border == null ? null : idx.get(border);
                if (to == null) {
                    continue;
                }
                neighbours[written++] = to;
            }
            adj[from] = written == neighbours.length ? neighbours : Arrays.copyOf(neighbours, written);
        }

        this.codes = codeByIndex;
        this.indexByCode = Map.copyOf(idx);
        this.adjacency = adj;
    }

    // ----- int-indexed hot path (used by RoutingService) -----

    public int size() {
        return codes.length;
    }

    public int indexOf(String cca3) {
        Integer i = cca3 == null ? null : indexByCode.get(cca3);
        return i == null ? -1 : i;
    }

    public String code(int index) {
        return codes[index];
    }

    /**
     * Returns the neighbour indices of the given country. The returned array is
     * the internal storage — callers must treat it as read-only. Mutating it
     * would corrupt the graph shared across all concurrent requests.
     */
    public int[] neighbours(int index) {
        return adjacency[index];
    }

    // ----- string-based API (debug / tests) -----

    public boolean exists(String cca3) {
        return cca3 != null && indexByCode.containsKey(cca3);
    }

    public List<String> borders(String cca3) {
        int i = indexOf(cca3);
        if (i < 0) {
            return List.of();
        }
        int[] ns = adjacency[i];
        if (ns.length == 0) {
            return List.of();
        }
        String[] out = new String[ns.length];
        for (int k = 0; k < ns.length; k++) {
            out[k] = codes[ns[k]];
        }
        return List.of(out);
    }

    public Set<String> codes() {
        return indexByCode.keySet();
    }
}
