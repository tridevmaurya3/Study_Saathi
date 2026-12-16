package com.tridev.studysaathi;

import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.tridev.studysaathi.view.StudyWhiteboardView;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class WhiteboardDrawingTest {
    @Test public void strokesSurviveUndoRedoAndDraftRestore() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            StudyWhiteboardView board=new StudyWhiteboardView(context,null);
            board.layout(0,0,500,700);
            long time=SystemClock.uptimeMillis();
            MotionEvent down=MotionEvent.obtain(time,time,MotionEvent.ACTION_DOWN,100,100,0);
            MotionEvent move=MotionEvent.obtain(time,time+30,MotionEvent.ACTION_MOVE,200,200,0);
            MotionEvent up=MotionEvent.obtain(time,time+60,MotionEvent.ACTION_UP,250,250,0);
            try{board.onTouchEvent(down);board.onTouchEvent(move);board.onTouchEvent(up);}
            finally{down.recycle();move.recycle();up.recycle();}
            assertFalse(board.isBlank());assertNotNull(board.createDigitalInk());
            String draft=board.serializeDraft();
            board.undo();assertTrue(board.isBlank());board.redo();assertFalse(board.isBlank());
            board.resetAfterConversion();assertTrue(board.isBlank());assertFalse(board.canUndo());
            board.restoreDraft(draft);assertFalse(board.isBlank());assertNotNull(board.createDigitalInk());
            android.graphics.Bitmap image=board.createCroppedBitmap();
            try{assertTrue(image.getWidth()<500);assertTrue(image.getHeight()<700);}finally{image.recycle();}
        });
    }
}
