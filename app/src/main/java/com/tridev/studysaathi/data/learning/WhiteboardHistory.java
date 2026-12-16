package com.tridev.studysaathi.data.learning;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/** Undo and redo retain strokes in order, including eraser strokes and clear operations. */
public final class WhiteboardHistory<T> {
    private final List<T> strokes = new ArrayList<>();
    private final Deque<Edit<T>> undo = new ArrayDeque<>();
    private final Deque<Edit<T>> redo = new ArrayDeque<>();

    public List<T> strokes() { return Collections.unmodifiableList(strokes); }
    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }

    public void add(T stroke) {
        strokes.add(stroke);
        record(new Edit<>(Collections.singletonList(stroke), false));
    }

    public void reset() { strokes.clear(); undo.clear(); redo.clear(); }

    public void clear() {
        if (strokes.isEmpty()) return;
        record(new Edit<>(new ArrayList<>(strokes), true));
        strokes.clear();
    }

    private void record(Edit<T> edit) {
        undo.push(edit);
        redo.clear();
    }

    public void undo() {
        if (!canUndo()) return;
        Edit<T> edit = undo.pop();
        if (edit.clear) strokes.addAll(edit.strokes);
        else strokes.remove(strokes.size() - 1);
        redo.push(edit);
    }

    public void redo() {
        if (!canRedo()) return;
        Edit<T> edit = redo.pop();
        if (edit.clear) strokes.clear();
        else strokes.addAll(edit.strokes);
        undo.push(edit);
    }

    private static final class Edit<T> {
        final List<T> strokes;
        final boolean clear;

        Edit(List<T> strokes, boolean clear) {
            this.strokes = strokes;
            this.clear = clear;
        }
    }
}
