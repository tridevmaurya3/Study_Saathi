package com.tridev.studysaathi;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class IdentityProfileTest {
    @Test public void parentAndStudentUseSeparateIdentityArguments() {
        Context c = ApplicationProvider.getApplicationContext();
        Intent parent = IdentityProfileActivity.intent(c, true);
        Intent student = IdentityProfileActivity.studentIntent(c, 42);
        assertEquals(IdentityProfileActivity.class.getName(), parent.getComponent().getClassName());
        assertTrue(parent.getBooleanExtra("parent_identity", false));
        assertFalse(student.getBooleanExtra("parent_identity", true));
        assertEquals(42L, student.getLongExtra("student_identity_id", 0));
    }
    @Test public void studentCardAndParentProgressCardRetainInitialAndPhotoLayers() {
        Context context = new androidx.appcompat.view.ContextThemeWrapper(
                ApplicationProvider.getApplicationContext(), R.style.Theme_StudySaathi);
        LayoutInflater inflater = LayoutInflater.from(context);
        FrameLayout frame = new FrameLayout(context);
        View student = inflater.inflate(R.layout.item_student_profile, frame, false);
        assertNotNull(student.findViewById(R.id.textProfileInitial));
        assertEquals(View.INVISIBLE, student.findViewById(R.id.imageStudentProfilePhoto).getVisibility());
        View parent = inflater.inflate(R.layout.item_parent_profile_summary, frame, false);
        assertNotNull(parent.findViewById(R.id.textParentInitial));
        assertEquals(View.INVISIBLE, parent.findViewById(R.id.imageParentStudentPhoto).getVisibility());
    }
}
