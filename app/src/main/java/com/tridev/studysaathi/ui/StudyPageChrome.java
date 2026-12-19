package com.tridev.studysaathi.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.button.MaterialButton;
import com.tridev.studysaathi.AskStudySaathiActivity;
import com.tridev.studysaathi.ChapterNotesActivity;
import com.tridev.studysaathi.DashboardActivity;
import com.tridev.studysaathi.LearningLabActivity;
import com.tridev.studysaathi.LearningProgressActivity;
import com.tridev.studysaathi.ReminderSettingsActivity;
import com.tridev.studysaathi.RevisionActivity;
import com.tridev.studysaathi.SmartStudyPlanActivity;
import com.tridev.studysaathi.WeeklyStudyActivity;
import com.tridev.studysaathi.MainActivity;
import com.tridev.studysaathi.IdentityProfileActivity;
import com.tridev.studysaathi.StudentProfileActivity;
import com.tridev.studysaathi.ParentDashboardActivity;
import com.tridev.studysaathi.R;
import com.tridev.studysaathi.SettingsActivity;
import com.tridev.studysaathi.UserModeSelectionActivity;

public final class StudyPageChrome {
    private static final String HEADER_TAG = "study_page_header";

    private StudyPageChrome() {}

    public static void apply(AppCompatActivity activity) {
        View content = activity.findViewById(android.R.id.content);
        if (content == null) return;
        View header = content.findViewWithTag(HEADER_TAG);
        if (header == null) return;

        boolean home = activity instanceof DashboardActivity;
        boolean parent = activity instanceof ParentDashboardActivity;
        ImageView avatar = header.findViewById(R.id.study_header_avatar);
        if (avatar == null) {
            avatar = createAvatar(activity, header, home, parent);
        }
        if (!(activity instanceof MainActivity) && !(activity instanceof UserModeSelectionActivity)) {
            boolean parentIdentity = parent || (activity instanceof IdentityProfileActivity
                    ? ((IdentityProfileActivity) activity).isParentProfile() : ProfileIdentity.isParentContext(activity));
            if (activity instanceof IdentityProfileActivity && !parentIdentity) {
                StudyProfilePhoto.refreshForProfile(activity, avatar, ((IdentityProfileActivity) activity).displayedStudent());
            } else if (activity instanceof StudentProfileActivity) {
                StudyProfilePhoto.refreshForProfile(activity, avatar, ((StudentProfileActivity) activity).displayedStudent());
            } else StudyProfilePhoto.refresh(activity, avatar, parentIdentity);
            if (home) {
                ImageView drawerAvatar = activity.findViewById(R.id.studyMenuAvatar);
                if (drawerAvatar != null) StudyProfilePhoto.refresh(activity, drawerAvatar, false);
                ImageView profilePhoto = activity.findViewById(R.id.imageDrawerProfilePhoto);
                if (profilePhoto != null) StudyProfilePhoto.refresh(activity, profilePhoto, false);
            }
        }
    }

    private static ImageView createAvatar(
            AppCompatActivity activity, View header, boolean home, boolean parent) {
        int surface = activity.getColor(R.color.ss_surface);
        int outline = activity.getColor(R.color.ss_outline);
        int ink = activity.getColor(R.color.ss_primary);
        header.setBackground(shape(activity, surface, 18, outline));
        header.setElevation(0);
        int verticalSpacing = dp(activity, 4);
        ViewGroup.LayoutParams headerParams = header.getLayoutParams();
        if (headerParams.height > 0) {
            headerParams.height += verticalSpacing;
            header.setLayoutParams(headerParams);
        }
        if (header.getMinimumHeight() > 0) {
            header.setMinimumHeight(header.getMinimumHeight() + verticalSpacing);
        }
        ImageButton avatar = new ImageButton(activity);
        avatar.setId(R.id.study_header_avatar);
        avatar.setBackground(touchSurface(activity, R.color.ss_blue_soft, 24));
        avatar.setClipToOutline(true);
        avatar.setContentDescription(activity.getString(R.string.study_header_profile));
        avatar.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 8));
        avatar.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        avatar.setImageResource(R.drawable.ic_study_person);
        avatar.setImageTintList(ColorStateList.valueOf(ink));
        int size = dp(activity, 40);
        if (home) {
            DashboardActivity dashboard = (DashboardActivity) activity;
            avatar.setOnClickListener(v -> dashboard.openProfileDrawer());
            avatar.setOnLongClickListener(v -> dashboard.chooseProfilePhoto());
        } else if (parent) {
            avatar.setOnClickListener(v -> ((ParentDashboardActivity) activity).openHeaderProfile());
        } else if (activity instanceof IdentityProfileActivity || activity instanceof StudentProfileActivity || activity instanceof MainActivity
                || activity instanceof UserModeSelectionActivity) {
            avatar.setClickable(false);
            avatar.setFocusable(false);
        } else {
            avatar.setOnClickListener(v -> {
                boolean parentContext = ProfileIdentity.isParentContext(activity);
                if (parentContext && !ProfileIdentity.isParentMode())
                    activity.startActivity(new Intent(activity, ParentDashboardActivity.class));
                else activity.startActivity(IdentityProfileActivity.intent(activity, parentContext));
            });
        }

        if (header instanceof Toolbar) {
            Toolbar toolbar = (Toolbar) header;
            if (header.getId() == R.id.toolbarSchoolCurriculumSetup
                    || header.getId() == R.id.toolbarBookCoverScan
                    || activity instanceof com.tridev.studysaathi.ConnectedAppsActivity) {
                toolbar.setTitleTextAppearance(activity, R.style.TextAppearance_StudySaathi_CompactPageTitle);
                toolbar.setSubtitleTextAppearance(activity, R.style.TextAppearance_StudySaathi_CompactPageSubtitle);
            } else {
                toolbar.setTitleTextAppearance(activity, R.style.TextAppearance_StudySaathi_Heading);
            }
            toolbar.setTitleTextColor(activity.getColor(R.color.ss_text_primary));
            toolbar.setSubtitleTextColor(activity.getColor(R.color.ss_text_secondary));
            toolbar.setContentInsetsRelative(dp(activity, 10), dp(activity, 8));
            toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
            for (int index = 0; index < toolbar.getChildCount(); index++) {
                View child = toolbar.getChildAt(index);
                if (child instanceof ImageButton) {
                    child.setBackground(touchSurface(activity, R.color.ss_background, 24));
                }
            }
            toolbar.addView(avatar, new Toolbar.LayoutParams(size, size, Gravity.END | Gravity.CENTER_VERTICAL));
            return avatar;
        }

        LinearLayout row = (LinearLayout) header;
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(activity, 10), dp(activity, 7), dp(activity, 8), dp(activity, 7));
        View navigation = PersistentNavigationController.findNavigationView(row);
        if (navigation instanceof TextView) {
            styleNavigation(activity, (TextView) navigation, parent ? R.drawable.ic_study_menu : R.drawable.ic_arrow_back);
        } else if (home) {
            ImageView menu = new ImageView(activity);
            menu.setImageResource(R.drawable.ic_study_menu);
            menu.setImageTintList(ColorStateList.valueOf(ink));
            menu.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            ViewGroup button = (ViewGroup) navigation;
            button.removeAllViews();
            button.addView(menu, new ViewGroup.LayoutParams(-1, -1));
        }
        if (navigation == null && !parent) {
            ImageButton back = new ImageButton(activity);
            back.setId(R.id.study_header_back);
            back.setImageResource(R.drawable.ic_arrow_back);
            back.setImageTintList(ColorStateList.valueOf(ink));
            back.setBackground(touchSurface(activity, R.color.ss_background, 24));
            back.setContentDescription(activity.getString(R.string.study_header_back));
            back.setOnClickListener(v -> activity.getOnBackPressedDispatcher().onBackPressed());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(activity, 40), dp(activity, 40));
            params.setMarginEnd(dp(activity, 6));
            row.addView(back, 0, params);
        }

        int labelIndex = navigation == null && parent ? 0 : 1;
        View labelGroup = row.getChildAt(labelIndex);
        if (labelGroup instanceof LinearLayout) {
            styleLabels(activity, (LinearLayout) labelGroup);
        }
        if (home) {
            ImageView brand = new ImageView(activity);
            brand.setImageResource(R.mipmap.ic_launcher_round);
            brand.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(activity, 38), dp(activity, 38));
            params.setMarginEnd(dp(activity, 8));
            row.addView(brand, labelIndex, params);
        } else if (!parent && row.getChildCount() <= 2) {
            ImageView module = new ImageView(activity);
            module.setImageResource(pageIcon(activity));
            module.setImageTintList(ColorStateList.valueOf(ink));
            module.setBackground(shape(activity, activity.getColor(R.color.ss_blue_soft), 12, Color.TRANSPARENT));
            module.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            module.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(activity, 34), dp(activity, 34));
            params.setMarginEnd(dp(activity, 6));
            row.addView(module, labelIndex, params);
        }
        row.addView(avatar, new LinearLayout.LayoutParams(size, size));
        return avatar;
    }

    private static int pageIcon(AppCompatActivity activity) {
        if (activity instanceof com.tridev.studysaathi.ConnectedAppsActivity) return R.drawable.ic_digital_study_link;
        if (activity instanceof AskStudySaathiActivity || activity instanceof LearningLabActivity) {
            return R.drawable.ic_study_ai;
        }
        if (activity instanceof LearningProgressActivity) return R.drawable.ic_study_chart;
        if (activity instanceof ChapterNotesActivity) return R.drawable.ic_study_note;
        if (activity instanceof SmartStudyPlanActivity || activity instanceof WeeklyStudyActivity) {
            return R.drawable.ic_study_calendar;
        }
        if (activity instanceof RevisionActivity || activity instanceof ReminderSettingsActivity) {
            return R.drawable.ic_study_clock;
        }
        if (activity instanceof SettingsActivity) return R.drawable.ic_study_check;
        return R.drawable.ic_study_book;
    }

    private static void styleLabels(AppCompatActivity activity, LinearLayout labels) {
        if (labels.getChildCount() < 2 || !(labels.getChildAt(0) instanceof TextView)
                || !(labels.getChildAt(1) instanceof TextView)) return;
        TextView title = (TextView) labels.getChildAt(0);
        title.setTextSize(activity instanceof com.tridev.studysaathi.LessonActivity ? 20 : 16);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setTextColor(activity.getColor(R.color.ss_text_primary));
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setMaxLines(2);
        TextView subtitle = (TextView) labels.getChildAt(1);
        subtitle.setTextSize(activity instanceof com.tridev.studysaathi.LessonActivity ? 13 : 11);
        subtitle.setMaxLines(2);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        subtitle.setTextColor(activity.getColor(R.color.ss_text_secondary));
    }

    private static void styleNavigation(AppCompatActivity activity, TextView button, int icon) {
        button.setText(null);
        button.setGravity(Gravity.CENTER);
        button.setPadding(0, 0, 0, 0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        ViewGroup.LayoutParams params = button.getLayoutParams();
        params.width = dp(activity, 40);
        params.height = dp(activity, 40);
        button.setLayoutParams(params);
        if (button instanceof MaterialButton) {
            MaterialButton material = (MaterialButton) button;
            material.setIconResource(icon);
            material.setIconSize(dp(activity, 20));
            material.setIconPadding(0);
            material.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            material.setIconTint(ColorStateList.valueOf(activity.getColor(R.color.ss_primary)));
            material.setCornerRadius(dp(activity, 24));
            material.setStrokeWidth(0);
            material.setBackgroundTintList(ColorStateList.valueOf(activity.getColor(R.color.ss_background)));
        } else {
            Drawable arrow = AppCompatResources.getDrawable(activity, icon).mutate();
            arrow.setTint(activity.getColor(R.color.ss_primary));
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(arrow, null, null, null);
            int pad = dp(activity, 8);
            button.setPadding(pad, 0, pad, 0);
            button.setBackground(touchSurface(activity, R.color.ss_background, 24));
        }
        if (icon == R.drawable.ic_arrow_back) {
            button.setContentDescription(activity.getString(R.string.study_header_back));
        }
    }

    private static GradientDrawable shape(android.content.Context context, int fill, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(context, radius));
        if (stroke != Color.TRANSPARENT) drawable.setStroke(dp(context, 1), stroke);
        return drawable;
    }

    private static RippleDrawable touchSurface(AppCompatActivity activity, int color, int radius) {
        int fill = activity.getColor(color);
        int ripple = ColorUtils.setAlphaComponent(activity.getColor(R.color.ss_primary), 32);
        return new RippleDrawable(ColorStateList.valueOf(ripple), shape(activity, fill, radius, Color.TRANSPARENT), null);
    }

    static int dp(android.content.Context context, int size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }
}

