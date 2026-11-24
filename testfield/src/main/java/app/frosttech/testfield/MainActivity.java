package app.frosttech.testfield;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;

/**
 * One text box that takes focus and asks for the keyboard. Test scripts type into it and read it back.
 * Intent extras: "type" = "text" (default), "password", "email", "url", "number" chooses the field kind.
 */
public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        EditText field = new EditText(this);
        field.setId(android.R.id.edit);
        field.setContentDescription("testfield");
        field.setTextColor(0xFF000000); // dark text on the light page: typed and composing text show up in screenshots
        field.setBackgroundColor(0xFFFFFFFF);
        field.setMinLines(4);
        field.setTextSize(24);
        field.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String kind = getIntent().getStringExtra("type");
        int type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        if ("password".equals(kind)) type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        else if ("email".equals(kind)) type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
        else if ("url".equals(kind)) type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI;
        else if ("number".equals(kind)) type = InputType.TYPE_CLASS_NUMBER;
        field.setInputType(type);
        root.addView(field);
        setContentView(root);
        field.requestFocus();
    }
}
