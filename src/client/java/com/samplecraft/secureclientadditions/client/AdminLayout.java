package com.samplecraft.secureclientadditions.client;

import java.util.ArrayList;
import java.util.List;

/**
 * The layout of the menu of the administrator.
 *
 * <p>The menu draws itself and does not use the layout of the game. That means that the
 * size of the text has to be worked out here - and that it has to be worked out
 * <em>right</em>. A line that is too wide does not stop at the edge of the field: it
 * runs over it, over the neighbouring column and over the frame of the menu. A word
 * that is longer than the field is the worst case of that - it cannot be broken at a
 * space, because there is none.</p>
 *
 * <p>That is why the rules live in their own class and not in the screen: they are
 * pure, they take the width of a text as a number, and they can therefore be checked
 * with every window size that matters - and with the texts that the menu really
 * shows.</p>
 */
public final class AdminLayout {
	/** The width of the text of the game. */
	public interface Measurer {
		/**
		 * The width of a text in pixels.
		 *
		 * @param text the text
		 * @return the width
		 */
		int width(String text);
	}

	/** The dots that show that a text was cut off. */
	private static final String ELLIPSIS = "...";

	/** The smallest width of a tab that is still usable. */
	private static final int MIN_TAB_WIDTH = 24;

	/** The height of a line of text. */
	public static final int LINE_HEIGHT = 12;

	/** The height of a button in the text. */
	public static final int BUTTON_HEIGHT = 18;

	/**
	 * The distance between two buttons in the text.
	 *
	 * <p>Without it two buttons that follow each other would be one block - the
	 * reader would not see where the first one ends and the second one begins. The
	 * distance belongs to the button, so that the place of a button is the same in
	 * the drawing and when the mouse is tested.</p>
	 */
	public static final int BUTTON_GAP = 2;

	private AdminLayout() {
	}

	/**
	 * Breaks a text into lines that fit into a width.
	 *
	 * <p>The text is broken at the spaces. A word that is longer than the width is
	 * cut off hard - otherwise it would run over the edge of the field.</p>
	 *
	 * @param text the text
	 * @param width the width of the field
	 * @param measurer measures the width of a text
	 * @return the lines
	 */
	public static List<String> wrap(String text, int width, Measurer measurer) {
		List<String> lines = new ArrayList<>();

		if (text == null || text.isEmpty()) {
			return lines;
		}

		if (width <= 0) {
			lines.add(text);
			return lines;
		}

		StringBuilder line = new StringBuilder();

		for (String word : text.split(" ")) {
			String candidate = line.isEmpty() ? word : line + " " + word;

			if (!line.isEmpty() && measurer.width(candidate) > width) {
				lines.add(line.toString());
				line = new StringBuilder();
			}

			// Ein Wort, das allein zu breit ist, wird hart getrennt. Sonst
			// laeuft es ueber den Rand des Feldes hinaus.
			String rest = word;

			while (measurer.width(rest) > width) {
				String head = headThatFits(rest, width, measurer);

				lines.add(head);
				rest = rest.substring(head.length());
			}

			if (!line.isEmpty()) {
				line.append(' ');
			}

			line.append(rest);
		}

		if (!line.isEmpty()) {
			lines.add(line.toString());
		}

		return lines;
	}

	/**
	 * The longest beginning of a text that still fits into a width.
	 *
	 * @param text the text
	 * @param width the width
	 * @param measurer measures the width of a text
	 * @return the beginning of the text
	 */
	private static String headThatFits(String text, int width, Measurer measurer) {
		int length = text.length();

		while (length > 0) {
			String head = text.substring(0, length);

			if (measurer.width(head) <= width) {
				return head;
			}

			length--;
		}

		return "";
	}

	/**
	 * Cuts a text so that it fits into a width.
	 *
	 * <p>The text that is too long is cut off and the three dots show that there was
	 * more.</p>
	 *
	 * @param text the text
	 * @param width the width
	 * @param measurer measures the width of a text
	 * @return the text, cut off if it was too long
	 */
	public static String trim(String text, int width, Measurer measurer) {
		if (text == null) {
			return "";
		}

		if (width <= 0) {
			return "";
		}

		if (measurer.width(text) <= width) {
			return text;
		}

		int dots = measurer.width(ELLIPSIS);

		if (dots > width) {
			return "";
		}

		return headThatFits(text, width - dots, measurer) + ELLIPSIS;
	}

	/**
	 * The places of the menu.
	 *
	 * <p>They are worked out once and used for the drawing, for the mouse and for the
	 * check of the layout. That is the only way to be sure that the field of the text
	 * is exactly the field in which the text is drawn.</p>
	 */
	public record Geometry(int left, int right, int top, int bottom, int tabTop, int tabWidth,
			int contentLeft, int contentWidth, int contentTop, int contentBottom,
			int footerTop) {
	}

	/**
	 * The places of the menu in a window.
	 *
	 * @param width the width of the window
	 * @param height the height of the window
	 * @param tabs the number of the pages
	 * @param margin the distance to the border of the window
	 * @param tabHeight the height of the row of the pages
	 * @param footerHeight the height of the row at the bottom
	 * @return the places
	 */
	public static Geometry geometry(int width, int height, int tabs, int margin, int tabHeight,
			int footerHeight) {
		int left = margin;
		int right = width - margin;
		int top = margin;
		int bottom = height - margin;

		int tabTop = top + 22;
		int tabWidth = tabWidth(left, right, tabs, 2);

		int contentLeft = left + 8;
		int contentWidth = right - left - 16 - 6;
		int contentTop = tabTop + tabHeight + 6;
		int contentBottom = bottom - 26;

		return new Geometry(left, right, top, bottom, tabTop, tabWidth, contentLeft,
				contentWidth, contentTop, contentBottom, bottom - footerHeight);
	}

	/**
	 * The width of one tab of the row of the pages.
	 *
	 * <p>The row fills the whole width of the menu. If it is too narrow for the pages,
	 * the text of the pages is cut off - the pages stay usable, and the text of the
	 * page that is shown is written out in the field below.</p>
	 *
	 * @param left the left edge of the menu
	 * @param right the right edge of the menu
	 * @param tabs the number of the pages
	 * @param gap the distance between two pages
	 * @return the width of one page
	 */
	public static int tabWidth(int left, int right, int tabs, int gap) {
		if (tabs <= 0) {
			return 0;
		}

		int width = (right - left - (tabs - 1) * gap) / tabs;

		return Math.max(MIN_TAB_WIDTH, width);
	}

	/**
	 * Whether a line is inside the field.
	 *
	 * <p>A line must be <strong>completely</strong> inside. A line that begins at the
	 * lower edge would run over the border of the field and over the button below it,
	 * and a line that ends at the upper edge would run over the row of the pages.
	 * The text of a line that does not fit is not drawn at all - the field shows the
	 * text without a half line.</p>
	 *
	 * @param y the upper edge of the line
	 * @param height the height of the line
	 * @param top the upper edge of the field
	 * @param bottom the lower edge of the field
	 * @return whether the line is drawn
	 */
	public static boolean isVisible(int y, int height, int top, int bottom) {
		return y >= top && y + height <= bottom;
	}

	/**
	 * The size of the thumb of the scroll bar.
	 *
	 * <p>The thumb shows how much of the text is visible. It is never bigger than the
	 * bar itself, and it is never so small that it cannot be grabbed.</p>
	 *
	 * @param barHeight the height of the bar
	 * @param content the height of the whole text
	 * @return the height of the thumb
	 */
	public static int thumbHeight(int barHeight, int content) {
		if (content <= 0 || barHeight <= 0) {
			return barHeight;
		}

		int thumb = barHeight * barHeight / (barHeight + content);

		return Math.max(1, Math.min(barHeight, thumb));
	}

	/**
	 * Rounds a value down to a whole number of lines.
	 *
	 * <p>The text of the menu scrolls in whole lines. A line that is only half visible
	 * would run over the row of the pages, and the text would jump while the wheel is
	 * turned.</p>
	 *
	 * @param value the value
	 * @param lineHeight the height of a line
	 * @return the value, rounded down to a whole number of lines
	 */
	public static int alignedToLine(int value, int lineHeight) {
		if (lineHeight <= 0) {
			return value;
		}

		return (value / lineHeight) * lineHeight;
	}

	/**
	 * The height of a line of the menu.
	 *
	 * <p>The drawing, the test of the mouse and the greatest scroll must all use the
	 * same height - otherwise a button would be drawn in one place and clicked in
	 * another. The distance between two buttons belongs to the button above it.</p>
	 *
	 * @param button whether the line is a button
	 * @param lines how many lines of text the line takes
	 * @return the height of the line
	 */
	public static int rowHeight(boolean button, int lines) {
		return button ? BUTTON_HEIGHT + BUTTON_GAP : LINE_HEIGHT * lines;
	}

	/**
	 * The greatest value the scroll may have.
	 *
	 * <p>The text may be scrolled until its last line is at the lower edge of the
	 * field. A scroll that is greater would show an empty field.</p>
	 *
	 * @param contentHeight the height of the whole text
	 * @param visibleHeight the height of the field
	 * @return the greatest value the scroll may have
	 */
	public static int maxScroll(int contentHeight, int visibleHeight) {
		return Math.max(0, contentHeight - visibleHeight);
	}

	/**
	 * The upper edge of the thumb of the scroll bar.
	 *
	 * <p>The thumb shows which part of the text is seen. It follows the scroll, and it
	 * stays inside the bar.</p>
	 *
	 * @param barHeight the height of the bar
	 * @param thumb the height of the thumb
	 * @param scroll how far the text is scrolled
	 * @param maxScroll the greatest value the scroll may have
	 * @return the upper edge of the thumb
	 */
	public static int thumbTop(int barHeight, int thumb, int scroll, int maxScroll) {
		if (maxScroll <= 0) {
			return 0;
		}

		int top = (barHeight - thumb) * scroll / maxScroll;

		return Math.max(0, Math.min(barHeight - thumb, top));
	}
}
