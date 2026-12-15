package com.tridev.studysaathi;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.tridev.studysaathi.view.StudyWhiteboardView;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class StudentCompactUiTest {
    @Test public void profileNameRemainsVisibleAboveKeyboard() {
        try (ActivityScenario<StudentProfileActivity> scenario =
                     ActivityScenario.launch(StudentProfileActivity.class)) {
            scenario.onActivity(activity -> {
                EditText editor = activity.findViewById(R.id.editStudentName);
                editor.requestFocus();
                editor.setText("आरव");
                WindowCompat.getInsetsController(activity.getWindow(), editor)
                        .show(WindowInsetsCompat.Type.ime());
            });
            AtomicBoolean ready = new AtomicBoolean();
            long deadline = SystemClock.elapsedRealtime() + 8_000;
            do {
                scenario.onActivity(activity -> {
                    EditText editor = activity.findViewById(R.id.editStudentName);
                    Rect visible = new Rect();
                    WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(editor);
                    ready.set(insets != null && insets.isVisible(WindowInsetsCompat.Type.ime())
                            && editor.getGlobalVisibleRect(visible)
                            && visible.height() >= editor.getHeight()
                            && "आरव".contentEquals(editor.getText()));
                });
                if (ready.get()) return;
                SystemClock.sleep(100);
            } while (SystemClock.elapsedRealtime() < deadline);
            fail("Profile editor did not stay visible with the keyboard open.");
        }
    }

    @Test public void whiteboardShapeEraseAndUndoWorkWithGridEnabled() {
        try (ActivityScenario<WhiteboardActivity> scenario =
                     ActivityScenario.launch(WhiteboardActivity.class)) {
            AtomicBoolean laidOut = new AtomicBoolean();
            long deadline = SystemClock.elapsedRealtime() + 5_000;
            do {
                scenario.onActivity(activity -> {
                    View board = activity.findViewById(R.id.studyWhiteboard);
                    laidOut.set(board.getWidth() > 0 && board.getHeight() > 0);
                });
                if (!laidOut.get()) SystemClock.sleep(50);
            } while (!laidOut.get() && SystemClock.elapsedRealtime() < deadline);
            assertTrue("Whiteboard did not lay out", laidOut.get());
            scenario.onActivity(activity -> {
                StudyWhiteboardView board = activity.findViewById(R.id.studyWhiteboard);
                board.setGrid(true);
                assertTrue(board.isBlank());
                board.setTool(StudyWhiteboardView.Tool.LINE);
                stroke(board);
                assertFalse(board.isBlank());
                board.setTool(StudyWhiteboardView.Tool.ERASER);
                stroke(board);
                assertTrue(board.isBlank());
                board.undo();
                assertFalse(board.isBlank());
                board.redo();
                assertTrue(board.isBlank());
            });
        }
    }

    private static void stroke(StudyWhiteboardView board) {
        long now = SystemClock.uptimeMillis();
        float start = board.getWidth() * .25f;
        float end = board.getWidth() * .75f;
        float y = board.getHeight() * .5f;
        dispatch(board, now, MotionEvent.ACTION_DOWN, start, y);
        dispatch(board, now, MotionEvent.ACTION_MOVE, end, y);
        dispatch(board, now, MotionEvent.ACTION_UP, end, y);
    }

    private static void dispatch(View board, long time, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(time, time, action, x, y, 0);
        try {
            board.dispatchTouchEvent(event);
        } finally {
            event.recycle();
        }
    }
}
