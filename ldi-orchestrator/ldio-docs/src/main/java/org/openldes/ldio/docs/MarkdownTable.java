package org.openldes.ldio.docs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A Markdown table with left-aligned, padded columns, in the style of the hand-written tables in docs/_ldio.
 */
class MarkdownTable {
	private final List<String> headers;
	private final List<List<String>> rows = new ArrayList<>();

	MarkdownTable(String... headers) {
		this.headers = List.of(headers);
	}

	MarkdownTable row(String... cells) {
		if (cells.length != headers.size()) {
			throw new IllegalArgumentException("Expected %d cells, got %d".formatted(headers.size(), cells.length));
		}
		rows.add(Arrays.stream(cells).map(MarkdownTable::escape).toList());
		return this;
	}

	String render() {
		int[] widths = new int[headers.size()];
		for (int i = 0; i < widths.length; i++) {
			widths[i] = headers.get(i).length();
			for (List<String> row : rows) {
				widths[i] = Math.max(widths[i], row.get(i).length());
			}
		}
		StringBuilder table = new StringBuilder();
		table.append(line(headers, widths));
		table.append(separator(widths));
		rows.forEach(row -> table.append(line(row, widths)));
		return table.toString();
	}

	private static String line(List<String> cells, int[] widths) {
		List<String> padded = new ArrayList<>();
		for (int i = 0; i < cells.size(); i++) {
			padded.add(pad(cells.get(i), widths[i]));
		}
		return "| " + String.join(" | ", padded) + " |\n";
	}

	private static String separator(int[] widths) {
		List<String> parts = new ArrayList<>();
		for (int width : widths) {
			parts.add(":" + "-".repeat(width + 1));
		}
		return parts.stream().collect(Collectors.joining("|", "|", "|\n"));
	}

	private static String pad(String value, int width) {
		return value + " ".repeat(width - value.length());
	}

	/** Keeps a cell on one line and stops a '|' in the text from starting a new column. */
	private static String escape(String cell) {
		return cell == null ? "" : cell.replace("\r", "").replace("\n", " ").replace("|", "\\|").trim();
	}
}
