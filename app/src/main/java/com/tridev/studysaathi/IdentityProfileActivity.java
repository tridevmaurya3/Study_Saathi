package com.tridev.studysaathi;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ContextThemeWrapper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.tridev.studysaathi.data.local.entity.StudentProfileEntity;
import com.tridev.studysaathi.data.repository.StudentProfileRepository;
import com.tridev.studysaathi.photo.StudyPhotoContract;
import com.tridev.studysaathi.ui.ProfileIdentity;
import com.tridev.studysaathi.ui.StudyPageChrome;
import com.tridev.studysaathi.ui.StudyProfilePhoto;
import java.util.List;
import java.util.Locale;

/** Separate identity screen, using the existing Study Saathi Material theme and photo editor. */
public final class IdentityProfileActivity extends AppCompatActivity {
    private static final String PARENT = "parent_identity";
    private static final String STUDENT = "student_identity_id";
    private boolean parent;
    private long requestedStudent;
    private StudentProfileEntity student;
    private String uid;
    private LinearLayout root, body;
    private StudentProfileRepository repository;
    private long pendingId, pendingCreated;
    private String pendingUid;
    private int generation;
    private final ActivityResultLauncher<Boolean> picker = registerForActivityResult(
            new StudyPhotoContract(), this::onPhotoResult);

    public static Intent intent(Context context, boolean parent) {
        return new Intent(context, IdentityProfileActivity.class).putExtra(PARENT, parent);
    }
    public static Intent studentIntent(Context context, long id) {
        return intent(context, false).putExtra(STUDENT, id);
    }
    public boolean isParentProfile() { return parent; }
    public StudentProfileEntity displayedStudent() { return student; }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        parent = getIntent().getBooleanExtra(PARENT, false);
        if (parent || ProfileIdentity.isParentMode()) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        requestedStudent = state == null ? getIntent().getLongExtra(STUDENT, 0) : state.getLong("requestedStudent", getIntent().getLongExtra(STUDENT, 0));
        if (state != null) {
            pendingId = state.getLong("pendingId");
            pendingCreated = state.getLong("pendingCreated");
            pendingUid = state.getString("pendingUid");
        }
        repository = new StudentProfileRepository(this);
        root = column();
        root.setBackgroundResource(R.drawable.bg_app_soft_mix);
        root.setPadding(dp(14), dp(8), dp(14), dp(12));
        LinearLayout header = row();
        header.setTag("study_page_header");
        TextView back = text("←", 27, R.color.ss_primary, true);
        back.setId(R.id.study_header_back);
        back.setContentDescription(getString(R.string.back));
        back.setGravity(Gravity.CENTER);
        back.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        back.setOnClickListener(v -> finish());
        header.addView(back);
        LinearLayout labels = column();
        labels.addView(text(getString(parent ? R.string.identity_parent_title : R.string.identity_student_title), 20, R.color.ss_text_primary, true));
        labels.addView(text(getString(parent ? R.string.identity_parent_subtitle : R.string.identity_student_subtitle), 12, R.color.ss_text_secondary, false));
        header.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        body = column();
        body.setPadding(0, dp(10), 0, dp(8));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }
    @Override protected void onResume() {
        super.onResume();
        reload();
    }
    @Override protected void onSaveInstanceState(@NonNull Bundle state) {
        state.putLong("requestedStudent", requestedStudent);
        state.putLong("pendingId", pendingId);
        state.putLong("pendingCreated", pendingCreated);
        state.putString("pendingUid", pendingUid);
        super.onSaveInstanceState(state);
    }
    private void reload() {
        int request = ++generation;
        if (parent) {
            FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
            if (current == null || !ProfileIdentity.isVerifiedParent(current.getUid())) {
                finish(); return;
            }
            uid = current.getUid();
            renderParent(current);
            repository.getAllProfiles(new StudentProfileRepository.ProfilesCallback() {
                @Override public void onSuccess(@NonNull List<StudentProfileEntity> profiles) {
                    if (!valid(request) || !ProfileIdentity.isVerifiedParent(uid)) return;
                    renderLinked(profiles);
                }
                @Override public void onError(@NonNull Exception e) { if (valid(request)) toast(R.string.identity_load_failed); }
            });
        } else {
            body.removeAllViews();
            StudentProfileRepository.SingleProfileCallback cb = new StudentProfileRepository.SingleProfileCallback() {
                @Override public void onSuccess(StudentProfileEntity value) {
                    if (!valid(request)) return;
                    student = value;
                    if (value == null) {
                        body.addView(text(getString(R.string.identity_no_student), 15, R.color.ss_text_secondary, false));
                        button(body, R.string.identity_manage_students, false, () -> openStudents());
                    } else renderStudent(value);
                    StudyPageChrome.apply(IdentityProfileActivity.this);
                }
                @Override public void onError(@NonNull Exception e) { if (valid(request)) toast(R.string.identity_load_failed); }
            };
            if (requestedStudent > 0) repository.getProfileById(requestedStudent, cb);
            else repository.getActiveProfile(cb);
        }
    }
    private boolean valid(int request) { return request == generation && !isFinishing() && !isDestroyed(); }
    private void renderParent(FirebaseUser user) {
        body.removeAllViews();
        String name = user.getDisplayName();
        if (name == null || name.trim().isEmpty()) name = getString(R.string.identity_parent_title);
        identityCard(name, getString(R.string.identity_parent_role), null);
        LinearLayout info = card(body, R.color.ss_blue_soft);
        heading(info, R.string.identity_personal_details);
        detail(info, R.string.identity_full_name, name);
        detail(info, R.string.identity_email, user.getEmail() == null ? "—" : user.getEmail());
        detail(info, R.string.identity_role, getString(R.string.identity_guardian));
        button(info, R.string.identity_edit, false, () -> editParent(user));
    }
    private void renderLinked(List<StudentProfileEntity> profiles) {
        LinearLayout linked = card(body, R.color.ss_blue_soft);
        heading(linked, R.string.identity_linked_students);
        for (StudentProfileEntity p : profiles) {
            LinearLayout line = row();
            line.addView(photo(p.getStudentName(), p, false, 44));
            LinearLayout labels = column();
            labels.setPadding(dp(10), 0, 0, 0);
            labels.addView(text(p.getStudentName(), 16, R.color.ss_text_primary, true));
            labels.addView(text(p.getEducationBoard()+" • "+p.getStudentClass()+" • "+p.getStudyMedium(), 12, R.color.ss_text_secondary, false));
            line.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            line.setPadding(0, dp(6), 0, dp(6));
            line.setOnClickListener(v -> startActivity(studentIntent(this, p.getProfileId())));
            linked.addView(line);
        }
        button(linked, R.string.identity_manage_students, false, this::openStudents);
        button(body, R.string.drawer_switch_account, false, () -> {
            if (!ProfileIdentity.isVerifiedParent(uid)) return;
            startActivity(new Intent(this, CloudAccountActivity.class).putExtra(CloudAccountActivity.EXTRA_SWITCH_ACCOUNT, true));
        });
    }
    private void renderStudent(StudentProfileEntity p) {
        identityCard(p.getStudentName(), getString(R.string.identity_student_role), p);
        LinearLayout info = card(body, R.color.ss_blue_soft);
        heading(info, R.string.identity_academic_details);
        detail(info, R.string.identity_board, p.getEducationBoard());
        detail(info, R.string.identity_class, p.getStudentClass());
        detail(info, R.string.identity_medium, p.getStudyMedium());
        detail(info, R.string.identity_explanation, p.getExplanationLanguage());
        button(info, R.string.identity_edit, true, () -> startActivity(new Intent(this, StudentProfileActivity.class)
                .putExtra(StudentProfileActivity.EXTRA_EDIT_PROFILE_ID, p.getProfileId())
                .putExtra(ProfileIdentity.EXTRA_PARENT_CONTEXT, ProfileIdentity.isParentContext(this))));
        button(body, R.string.drawer_switch_student, false, this::openStudents);
    }
    private void identityCard(String name, String role, StudentProfileEntity p) {
        LinearLayout card = card(body, R.color.ss_surface);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout frame = photo(name, p, parent, 104);
        ImageButton camera = new ImageButton(this);
        camera.setBackgroundResource(R.drawable.bg_drawer_camera);
        camera.setImageResource(R.drawable.ic_ask_camera);
        camera.setImageTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.ss_primary)));
        camera.setPadding(dp(8),dp(8),dp(8),dp(8));
        camera.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        camera.setContentDescription(getString(R.string.study_change_profile_photo));
        frame.addView(camera, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.END|Gravity.BOTTOM));
        camera.setOnClickListener(v -> choosePhoto());
        card.addView(frame);
        TextView title = text(name, 22, R.color.ss_text_primary, true);
        title.setGravity(Gravity.CENTER);
        card.addView(title);
        card.addView(text(role, 14, R.color.ss_text_secondary, false));
        button(card, R.string.study_change_profile_photo, false, this::choosePhoto);
    }
    private FrameLayout photo(String name, StudentProfileEntity p, boolean isParent, int size) {
        FrameLayout frame = new FrameLayout(this);
        frame.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));
        TextView initial = text(name == null || name.trim().isEmpty() ? "?" :
                new String(Character.toChars(name.trim().codePointAt(0))).toUpperCase(Locale.ROOT), size > 50 ? 34 : 20, R.color.ss_primary, true);
        initial.setBackgroundResource(R.drawable.bg_drawer_avatar);
        initial.setGravity(Gravity.CENTER);
        frame.addView(initial, new FrameLayout.LayoutParams(-1,-1));
        ImageView image = new ImageView(this);
        image.setId(R.id.identityPhoto);
        image.setBackgroundResource(R.drawable.bg_drawer_avatar);
        image.setClipToOutline(true);
        frame.addView(image, new FrameLayout.LayoutParams(-1,-1));
        if (isParent) StudyProfilePhoto.refreshParent(this,image); else StudyProfilePhoto.refreshForProfile(this,image,p);
        return frame;
    }
    private void choosePhoto() {
        if (parent ? !ProfileIdentity.isVerifiedParent(uid) : student == null) return;
        final String targetUid = parent ? uid : null;
        final long targetId = parent ? 0 : student.getProfileId(), targetCreated = parent ? 0 : student.getCreatedAt();
        new MaterialAlertDialogBuilder(this).setTitle(R.string.study_change_profile_photo)
                .setItems(new CharSequence[]{getString(R.string.identity_camera), getString(R.string.identity_gallery), getString(R.string.identity_remove_photo)}, (d, i) -> {
                    if (i == 2) {
                        new MaterialAlertDialogBuilder(this).setTitle(R.string.identity_remove_photo)
                                .setNegativeButton(android.R.string.cancel,null)
                                .setPositiveButton(android.R.string.ok,(dialog,w) -> StudyProfilePhoto.remove(this,targetUid,targetId,targetCreated,this::refreshPhoto)).show();
                    } else {
                        pendingUid = targetUid; pendingId = targetId; pendingCreated = targetCreated;
                        picker.launch(i == 0 ? StudyPhotoContract.CAMERA : StudyPhotoContract.GALLERY);
                    }
                }).show();
    }
    private void onPhotoResult(Uri uri) {
        if (uri == null) return;
        if (pendingUid != null) StudyProfilePhoto.saveParent(this,pendingUid,uri,this::refreshPhoto);
        else if (pendingId > 0) StudyProfilePhoto.saveStudent(this,pendingId,pendingCreated,uri,this::refreshPhoto);
        pendingUid = null; pendingId = 0; pendingCreated = 0;
    }
    private void refreshPhoto() { reload(); StudyPageChrome.apply(this); }
    private void editParent(FirebaseUser user) {
        if (!ProfileIdentity.isVerifiedParent(uid)) return;
        TextInputEditText field = new TextInputEditText(this);
        field.setSingleLine(true);
        field.setText(user.getDisplayName());
        field.setHint(R.string.identity_full_name);
        LinearLayout holder = column();
        holder.setPadding(dp(20),dp(8),dp(20),0);
        holder.addView(field, new LinearLayout.LayoutParams(-1,-2));
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.identity_edit).setView(holder).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(android.R.string.ok,null).create();
        dialog.setOnShowListener(v -> dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(w -> {
            String name = field.getText() == null ? "" : field.getText().toString().trim();
            if (name.isEmpty()) { field.setError(getString(R.string.identity_name_required)); return; }
            if (!ProfileIdentity.isVerifiedParent(user.getUid())) { dialog.dismiss(); return; }
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setEnabled(false);
            user.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(name).build()).addOnCompleteListener(task -> {
                if (isFinishing() || isDestroyed()) return;
                if (task.isSuccessful()) { dialog.dismiss(); reload(); }
                else { dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setEnabled(true); toast(R.string.identity_save_failed); }
            });
        }));
        dialog.show();
    }
    private void openStudents() { if (!parent) requestedStudent = 0;
        startActivity(new Intent(this, StudentProfilesActivity.class)
            .putExtra(ProfileIdentity.EXTRA_PARENT_CONTEXT, ProfileIdentity.isParentContext(this))); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(getColor(color));
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }
    private LinearLayout card(LinearLayout parent, int color) {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(18)); card.setCardElevation(0);
        card.setCardBackgroundColor(getColor(color));
        card.setStrokeColor(getColor(color == R.color.ss_surface ? R.color.ss_outline : R.color.ss_blue_border));
        card.setStrokeWidth(dp(1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin = dp(9);
        parent.addView(card,params);
        LinearLayout inner = column();
        inner.setPadding(dp(13),dp(12),dp(13),dp(12));
        card.addView(inner,new FrameLayout.LayoutParams(-1,-2));
        return inner;
    }
    private void heading(LinearLayout into,int label) { into.addView(text(getString(label),18,R.color.ss_text_primary,true)); }
    private void detail(LinearLayout into,int label,String value) {
        LinearLayout line = row();
        line.setPadding(0,dp(7),0,dp(7));
        line.addView(text(getString(label),14,R.color.ss_text_primary,true), new LinearLayout.LayoutParams(0,-2, 0.8f));
        TextView content = text(value,14,R.color.ss_text_secondary,false);
        line.addView(content,new LinearLayout.LayoutParams(0,-2,1.2f));
        into.addView(line);
        View divider = new View(this); divider.setBackgroundColor(getColor(R.color.ss_outline));
        into.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private void button(LinearLayout into,int text,boolean primary,Runnable action) {
        MaterialButton b = new MaterialButton(new ContextThemeWrapper(this,primary ? R.style.Widget_StudySaathi_Button_Primary : R.style.Widget_StudySaathi_Button_Outlined));
        b.setText(text); b.setAllCaps(false); b.setTextSize(14); b.setMinHeight(dp(44)); b.setMinimumHeight(dp(44));
        b.setCornerRadius(dp(18));
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(primary ? R.color.ss_primary : R.color.ss_surface)));
        b.setTextColor(getColor(primary ? R.color.ss_on_primary : R.color.ss_primary));
        b.setStrokeColor(android.content.res.ColorStateList.valueOf(getColor(R.color.ss_blue_border)));
        b.setStrokeWidth(primary ? 0 : dp(1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(5); into.addView(b,params);
        b.setOnClickListener(v -> action.run());
    }
    private void toast(int text) { Toast.makeText(this,text,Toast.LENGTH_SHORT).show(); }
}
