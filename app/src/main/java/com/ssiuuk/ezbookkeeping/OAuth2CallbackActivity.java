package com.ssiuuk.ezbookkeeping;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import com.ssiuuk.ezbookkeeping.data.OAuth2SignIn;

/** Receives ezbookkeeping://oauth2_callback from the browser and hands it to the sign-in screen. */
public class OAuth2CallbackActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Uri data = getIntent().getData();

        if (OAuth2SignIn.isCallback(data)) {
            // closes the browser tab, which runs on top of the sign-in screen
            Intent intent = new Intent(this, LoginActivity.class)
                .setData(data)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
        }

        finish();
    }
}
