package wbs.editor.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class WbsFilter {
    private WbsFilter() {
    }

    public static void linkParents(List<WbsItem> items) {
        Map<String, Integer> byWbs = new HashMap<>();
        for (int i = 0; i < items.size(); i++) {
            String wbs = items.get(i).wbsNo();
            if (!wbs.isEmpty()) {
                byWbs.putIfAbsent(wbs, i);
            }
        }
        Deque<Integer> stack = new ArrayDeque<>();
        for (int i = 0; i < items.size(); i++) {
            WbsItem item = items.get(i);
            int parent = parentByWbs(items, byWbs, item, i);
            while (!stack.isEmpty() && items.get(stack.peek()).level() >= item.level()) {
                stack.pop();
            }
            if (parent < 0 && !stack.isEmpty()) {
                parent = stack.peek();
            }
            item.setParentIndex(parent);
            stack.push(i);
        }
    }

    private static int parentByWbs(List<WbsItem> items, Map<String, Integer> byWbs, WbsItem item, int index) {
        String wbs = item.wbsNo();
        int dot = wbs.lastIndexOf('.');
        if (dot <= 0) {
            return -1;
        }
        Integer parent = byWbs.get(wbs.substring(0, dot));
        if (parent == null || parent >= index) {
            return -1;
        }
        return parent;
    }

    public static List<WbsRow> visible(List<WbsItem> items, String person) {
        return visible(items, person, "", "", false);
    }

    public static List<WbsRow> visible(List<WbsItem> items, String person, String nameKeyword) {
        return visible(items, person, "", nameKeyword, false);
    }

    public static List<WbsRow> visible(
            List<WbsItem> items, String person, String nameKeyword, boolean onlyWithActual) {
        return visible(items, person, "", nameKeyword, onlyWithActual);
    }

    public static List<WbsRow> visible(
            List<WbsItem> items,
            String person,
            String wbsNo,
            String nameKeyword,
            boolean onlyWithActual) {
        List<String> wantedWbs = filterTerms(wbsNo);
        List<String> keywords = filterTerms(nameKeyword).stream()
                .map(term -> term.toLowerCase(Locale.ROOT))
                .toList();
        boolean hasDetailFilter = !wantedWbs.isEmpty() || !keywords.isEmpty() || onlyWithActual;
        boolean[] keep = new boolean[items.size()];
        boolean[] owned = new boolean[items.size()];
        for (int i = 0; i < items.size(); i++) {
            WbsItem item = items.get(i);
            if (!assignedTo(item.assignee(), person)) {
                continue;
            }
            if (hasDetailFilter && !matchesDetailFilter(item, wantedWbs, keywords, onlyWithActual)) {
                continue;
            }
            owned[i] = true;
            for (int cursor = i, guard = 0; cursor >= 0 && guard < items.size(); guard++) {
                keep[cursor] = true;
                int parent = items.get(cursor).parentIndex();
                if (parent == cursor) {
                    break;
                }
                cursor = parent;
            }
        }
        List<WbsRow> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (!keep[i]) {
                continue;
            }
            int depth = 0;
            for (int cursor = items.get(i).parentIndex(), guard = 0; cursor >= 0 && guard < items.size(); guard++) {
                depth++;
                int parent = items.get(cursor).parentIndex();
                if (parent == cursor) {
                    break;
                }
                cursor = parent;
            }
            rows.add(new WbsRow(items.get(i), depth, owned[i]));
        }
        return rows;
    }

    /** Active detail filters (WBS / name / actual) are combined with OR. */
    private static boolean matchesDetailFilter(
            WbsItem item, List<String> wantedWbs, List<String> keywords, boolean onlyWithActual) {
        if (!wantedWbs.isEmpty() && wbsMatchesAny(item.wbsNo(), wantedWbs)) {
            return true;
        }
        if (!keywords.isEmpty() && nameContainsAny(item.name(), keywords)) {
            return true;
        }
        return onlyWithActual && item.actual() != null;
    }

    public static boolean wbsEquals(String wbsNo, String wanted) {
        String needle = Text.normalize(wanted);
        if (needle.isEmpty()) {
            return true;
        }
        return Text.normalize(wbsNo).equals(needle);
    }

    public static boolean wbsMatchesAny(String wbsNo, List<String> wanted) {
        if (wanted == null || wanted.isEmpty()) {
            return true;
        }
        String value = Text.normalize(wbsNo);
        for (String needle : wanted) {
            if (value.equals(needle)) {
                return true;
            }
        }
        return false;
    }

    public static boolean nameContains(String name, String keyword) {
        String needle = Text.normalize(keyword).toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) {
            return true;
        }
        return Text.normalize(name).toLowerCase(Locale.ROOT).contains(needle);
    }

    public static boolean nameContainsAny(String name, List<String> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            return true;
        }
        String value = Text.normalize(name).toLowerCase(Locale.ROOT);
        for (String needle : keywords) {
            if (value.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    /** Splits comma-separated filter text into normalized non-empty terms. */
    public static List<String> filterTerms(String text) {
        String cell = Text.normalize(text);
        if (cell.isEmpty()) {
            return List.of();
        }
        String[] parts = cell.split("[,，、]");
        List<String> terms = new ArrayList<>();
        for (String part : parts) {
            String term = Text.normalize(part);
            if (!term.isEmpty()) {
                terms.add(term);
            }
        }
        return terms;
    }

    public static boolean assignedTo(String assigneeCell, String person) {
        String wanted = Text.normalize(person);
        if (wanted.isEmpty()) {
            return true;
        }
        String cell = Text.normalize(assigneeCell);
        if (cell.equals(wanted)) {
            return true;
        }
        for (String token : tokens(cell)) {
            if (token.equals(wanted)) {
                return true;
            }
        }
        return false;
    }

    public static List<String> tokens(String assigneeCell) {
        String cell = Text.normalize(assigneeCell);
        if (cell.isEmpty()) {
            return List.of();
        }
        String[] parts = cell.split("[、,，/／・;；]");
        List<String> tokens = new ArrayList<>();
        for (String part : parts) {
            String token = Text.normalize(part);
            if (!token.isEmpty()) {
                tokens.add(token);
            }
        }
        return tokens;
    }
}
