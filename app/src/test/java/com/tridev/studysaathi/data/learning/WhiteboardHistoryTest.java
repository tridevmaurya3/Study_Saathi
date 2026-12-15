package com.tridev.studysaathi.data.learning;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class WhiteboardHistoryTest {
    @Test public void undoAndRedoPreserveInkAndEraserOrder() {
        WhiteboardHistory<String> board = new WhiteboardHistory<>();
        board.add("pen");
        board.add("eraser");
        board.add("rectangle");
        board.undo();
        board.undo();
        assertEquals(Collections.singletonList("pen"), board.strokes());
        board.redo();
        board.redo();
        assertEquals(Arrays.asList("pen", "eraser", "rectangle"), board.strokes());
    }

    @Test public void clearCanBeUndoneAndRedoneAsOneEdit() {
        WhiteboardHistory<String> board = new WhiteboardHistory<>();
        board.add("line");
        board.add("oval");
        board.clear();
        assertTrue(board.strokes().isEmpty());
        board.undo();
        assertEquals(Arrays.asList("line", "oval"), board.strokes());
        board.redo();
        assertTrue(board.strokes().isEmpty());
        board.undo();
        board.undo();
        assertEquals(Collections.singletonList("line"), board.strokes());
    }

    @Test public void drawingAfterUndoStartsANewHistory() {
        WhiteboardHistory<String> board = new WhiteboardHistory<>();
        board.clear();
        assertFalse(board.canUndo());
        board.add("old line");
        board.undo();
        board.add("new oval");
        assertFalse(board.canRedo());
        assertEquals(Collections.singletonList("new oval"), board.strokes());
    }
}
