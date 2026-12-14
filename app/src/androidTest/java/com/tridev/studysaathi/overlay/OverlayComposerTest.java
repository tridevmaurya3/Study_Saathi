package com.tridev.studysaathi.overlay;

import android.content.Context;
import android.view.View;
import android.widget.EditText;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class OverlayComposerTest {
    @Test public void emptyDraftShowsMicrophoneAndTextShowsPlainSend() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            EditText input = new EditText(context);
            OverlayComposerView composer = new OverlayComposerView(context, input);
            assertEquals(View.VISIBLE, composer.microphone.getVisibility());
            assertEquals(View.GONE, composer.send.getVisibility());
            assertEquals(View.INVISIBLE, composer.wave.getVisibility());

            input.setText("घटना क्षितिज समझाओ");
            composer.render(false, true, false);
            assertEquals(View.GONE, composer.microphone.getVisibility());
            assertEquals(View.VISIBLE, composer.send.getVisibility());
            assertTrue(composer.send.isEnabled());
            assertEquals(null, composer.send.getBackground());
        });
    }

    @Test public void listeningOrdersCancelWaveStopAndSendAndKeepsDraftAfterStop() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            EditText input = new EditText(context);
            OverlayComposerView composer = new OverlayComposerView(context, input);
            composer.render(true, false, false);
            composer.wave.setVisibility(View.VISIBLE);
            int width = (int) (320 * context.getResources().getDisplayMetrics().density);
            composer.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            composer.layout(0, 0, width, composer.getMeasuredHeight());
            assertTrue(composer.cancel.getLeft() < composer.stop.getLeft());
            assertEquals(View.VISIBLE, ((View) input.getParent()).getVisibility());
            assertEquals(View.GONE, composer.send.getVisibility());

            input.setText("नमूना बोला हुआ सवाल");
            composer.render(true, true, false);
            assertEquals(View.VISIBLE, composer.send.getVisibility());
            assertTrue(composer.send.isEnabled());
            composer.render(false, true, false);
            assertEquals("नमूना बोला हुआ सवाल", input.getText().toString());
            assertEquals(View.INVISIBLE, composer.wave.getVisibility());
            assertEquals(View.VISIBLE, composer.send.getVisibility());
        });
    }
}
