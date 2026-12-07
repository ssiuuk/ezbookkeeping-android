package com.ssiuuk.ezbookkeeping;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.browser.customtabs.CustomTabsIntent;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.ssiuuk.ezbookkeeping.data.Api;
import com.ssiuuk.ezbookkeeping.data.ApiException;
import com.ssiuuk.ezbookkeeping.data.Languages;
import com.ssiuuk.ezbookkeeping.data.OAuth2SignIn;
import com.ssiuuk.ezbookkeeping.data.Server;
import com.ssiuuk.ezbookkeeping.data.ServerStore;

import org.json.JSONObject;

/**
 * Native sign-in with username and password, including the two-factor step, and sign-in through the
 * server's OAuth 2.0 / OIDC provider (such as Pocket ID) in the system browser.
 */
public class LoginActivity extends BaseActivity {
    private Server server;
    private TextInputLayout loginNameLayout;
    private TextInputLayout passwordLayout;
    private TextInputLayout passcodeLayout;
    private TextInputEditText loginNameInput;
    private TextInputEditText passwordInput;
    private TextInputEditText passcodeInput;
    private MaterialButton signInButton;
    private LinearProgressIndicator progress;
    private View passwordStep;
    private View twoFactorStep;
    private String twoFactorToken;
    private boolean internalAuth = true;
    private String oauth2Name;
    private MaterialButton oauth2Button;
    private View linkStep;
    private TextInputLayout linkPasswordLayout;
    private TextInputLayout linkPasscodeLayout;
    private TextInputEditText linkPasswordInput;
    private TextInputEditText linkPasscodeInput;
    /** The provider's sign-in, waiting for the password of the account it matches */
    private String linkToken;
    private String linkVerifier;

    private final ActivityResultLauncher<Intent> webSignIn = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if (result.getResultCode() == RESULT_OK && result.getData() != null) {
            String token = result.getData().getStringExtra(WebActivity.EXTRA_TOKEN);
            String user = result.getData().getStringExtra(WebActivity.EXTRA_USER);

            if (token != null) {
                finishSignIn(token, user);
            }
        }
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        server = ServerStore.get(this).getActiveServer();

        if (server == null) {
            startActivity(new Intent(this, ServersActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_login);
        padForSystemBars(findViewById(R.id.scroll), true, true);

        loginNameLayout = findViewById(R.id.login_name_layout);
        passwordLayout = findViewById(R.id.password_layout);
        passcodeLayout = findViewById(R.id.passcode_layout);
        loginNameInput = findViewById(R.id.login_name);
        passwordInput = findViewById(R.id.password);
        passcodeInput = findViewById(R.id.passcode);
        signInButton = findViewById(R.id.sign_in_button);
        progress = findViewById(R.id.progress);
        passwordStep = findViewById(R.id.password_step);
        twoFactorStep = findViewById(R.id.two_factor_step);

        ((TextView) findViewById(R.id.title)).setText(getString(R.string.sign_in_to, server.getDisplayName()));

        Chip serverChip = findViewById(R.id.server_chip);
        serverChip.setText(server.getHostLabel());
        View.OnClickListener changeServer = view -> {
            startActivity(new Intent(this, ServersActivity.class));
        };
        serverChip.setOnClickListener(changeServer);
        serverChip.setOnCloseIconClickListener(changeServer);

        signInButton.setOnClickListener(view -> submit());
        TextView.OnEditorActionListener submitOnDone = (view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                submit();
                return true;
            }

            return false;
        };
        passwordInput.setOnEditorActionListener(submitOnDone);
        passcodeInput.setOnEditorActionListener(submitOnDone);

        oauth2Button = findViewById(R.id.oauth2_sign_in_button);
        oauth2Button.setOnClickListener(view -> startOAuth2SignIn());
        linkStep = findViewById(R.id.link_step);
        linkPasswordLayout = findViewById(R.id.link_password_layout);
        linkPasscodeLayout = findViewById(R.id.link_passcode_layout);
        linkPasswordInput = findViewById(R.id.link_password);
        linkPasscodeInput = findViewById(R.id.link_passcode);
        linkPasscodeInput.setOnEditorActionListener(submitOnDone);

        findViewById(R.id.web_sign_in_button).setOnClickListener(view ->
            webSignIn.launch(WebActivity.signInIntent(this)));

        String lastLoginName = server.getUser().optString("username", "");

        if (!lastLoginName.isEmpty()) {
            loginNameInput.setText(lastLoginName);
            passwordInput.requestFocus();
        }

        Api.checkServer(server.url, new Api.Callback<Api.ServerInfo>() {
            @Override
            public void onSuccess(Api.ServerInfo info) {
                internalAuth = info.internalAuth;

                if (info.oauth2) {
                    String language = Languages.current(LoginActivity.this);
                    oauth2Name = info.oauth2Name(language.isEmpty() ? Languages.matchTag(Languages.locale(LoginActivity.this)) : language);
                    oauth2Button.setText(getString(R.string.sign_in_with_provider, oauth2Name));
                    oauth2Button.setVisibility(linkToken == null ? View.VISIBLE : View.GONE);
                }

                if (!internalAuth && linkToken == null) {
                    passwordStep.setVisibility(View.GONE);
                    signInButton.setVisibility(View.GONE);
                    showMessage(getString(R.string.internal_auth_disabled));
                }
            }

            @Override
            public void onError(ApiException error) {
                // the sign-in itself reports a server that can't be reached
            }
        });

        handleOAuth2Callback(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOAuth2Callback(intent);
    }

    private void startOAuth2SignIn() {
        Uri page = OAuth2SignIn.start(this, server.url, oauth2Name);

        try {
            new CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, page);
        } catch (ActivityNotFoundException ex) {
            showMessage(getString(R.string.oauth2_no_browser));
        }
    }

    /** The browser came back with ezbookkeeping://oauth2_callback (see OAuth2CallbackActivity). */
    private void handleOAuth2Callback(Intent intent) {
        Uri data = intent == null ? null : intent.getData();

        if (!OAuth2SignIn.isCallback(data)) {
            return;
        }

        intent.setData(null);
        OAuth2SignIn signIn = OAuth2SignIn.finish(this, data);

        if (signIn == null || !server.url.equals(signIn.serverUrl)) {
            showMessage(getString(R.string.oauth2_sign_in_not_started));
            return;
        }

        String errorMessage = data.getQueryParameter("errorMessage");
        String token = data.getQueryParameter("token");

        if (errorMessage != null && !errorMessage.isEmpty()) {
            showMessage(errorMessage);
            return;
        }

        if (token == null || token.isEmpty()) {
            showMessage(getString(R.string.oauth2_sign_in_not_started));
            return;
        }

        String userName = data.getQueryParameter("userName");

        if (userName != null && !userName.isEmpty()) {
            // the provider's account matches an account here that isn't linked yet: its password links them
            linkToken = token;
            linkVerifier = signIn.verifier;
            twoFactorToken = null;
            passwordStep.setVisibility(View.GONE);
            twoFactorStep.setVisibility(View.GONE);
            linkStep.setVisibility(View.VISIBLE);
            oauth2Button.setVisibility(View.GONE);
            ((TextView) findViewById(R.id.link_title)).setText(R.string.link_account_title);
            ((TextView) findViewById(R.id.link_description)).setText(getString(R.string.link_account_description, signIn.providerName, userName));
            signInButton.setText(R.string.link_and_sign_in);
            signInButton.setVisibility(View.VISIBLE);
            linkPasswordInput.requestFocus();
            return;
        }

        authorizeOAuth2(token, signIn.verifier, null, null);
    }

    private void submitLink() {
        String password = linkPasswordInput.getText() == null ? "" : linkPasswordInput.getText().toString();
        String passcode = text(linkPasscodeInput);
        linkPasswordLayout.setError(password.isEmpty() ? getString(R.string.password) : null);
        linkPasscodeLayout.setError(!passcode.isEmpty() && passcode.length() != 6 ? getString(R.string.two_factor_description) : null);

        if (password.isEmpty() || (!passcode.isEmpty() && passcode.length() != 6)) {
            return;
        }

        authorizeOAuth2(linkToken, linkVerifier, password, passcode.isEmpty() ? null : passcode);
    }

    private void authorizeOAuth2(String token, String verifier, String password, String passcode) {
        JSONObject body = new JSONObject();

        try {
            body.put("appVerifier", verifier);

            if (password != null) {
                body.put("password", password);
            }

            if (passcode != null) {
                body.put("passcode", passcode);
            }
        } catch (Exception ex) {
            return;
        }

        setBusy(true);
        new Api(server).withToken(token).withoutBook().post("oauth2/authorize.json", body, result -> (JSONObject) result, new Api.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                setBusy(false);
                JSONObject user = result.optJSONObject("user");
                finishSignIn(result.optString("token"), user == null ? null : user.toString());
            }

            @Override
            public void onError(ApiException error) {
                setBusy(false);

                if (linkToken != null) {
                    // the server only takes one try per sign-in: start again from the provider
                    linkToken = null;
                    linkVerifier = null;
                    linkPasswordInput.setText(null);
                    linkPasscodeInput.setText(null);
                    linkStep.setVisibility(View.GONE);
                    oauth2Button.setVisibility(View.VISIBLE);
                    passwordStep.setVisibility(internalAuth ? View.VISIBLE : View.GONE);
                    signInButton.setVisibility(internalAuth ? View.VISIBLE : View.GONE);
                    signInButton.setText(R.string.sign_in);
                }

                showMessage(error.getMessage());
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Server active = ServerStore.get(this).getActiveServer();

        if (active != server) {
            // the user picked another server meanwhile
            startActivity(LaunchActivity.nextScreen(this, false));
            finish();
        }
    }

    private void submit() {
        if (linkToken != null) {
            submitLink();
            return;
        }

        if (twoFactorToken != null) {
            submitPasscode();
            return;
        }

        String loginName = text(loginNameInput);
        String password = passwordInput.getText() == null ? "" : passwordInput.getText().toString();
        loginNameLayout.setError(loginName.isEmpty() ? getString(R.string.username_or_email) : null);
        passwordLayout.setError(password.isEmpty() ? getString(R.string.password) : null);

        if (loginName.isEmpty() || password.isEmpty()) {
            return;
        }

        JSONObject body = new JSONObject();

        try {
            body.put("loginName", loginName);
            body.put("password", password);
        } catch (Exception ex) {
            return;
        }

        setBusy(true);
        new Api(server).withToken("").post("authorize.json", body, result -> (JSONObject) result, new Api.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                setBusy(false);

                if (result.optBoolean("need2FA")) {
                    twoFactorToken = result.optString("token");
                    passwordStep.setVisibility(View.GONE);
                    twoFactorStep.setVisibility(View.VISIBLE);
                    signInButton.setText(R.string.verify);
                    passcodeInput.requestFocus();
                    return;
                }

                JSONObject user = result.optJSONObject("user");
                finishSignIn(result.optString("token"), user == null ? null : user.toString());
            }

            @Override
            public void onError(ApiException error) {
                setBusy(false);
                passwordLayout.setError(error.getMessage());
            }
        });
    }

    private void submitPasscode() {
        String passcode = text(passcodeInput);

        if (passcode.length() != 6) {
            passcodeLayout.setError(getString(R.string.two_factor_description));
            return;
        }

        JSONObject body = new JSONObject();

        try {
            body.put("passcode", passcode);
        } catch (Exception ex) {
            return;
        }

        setBusy(true);
        new Api(server).withToken(twoFactorToken).post("2fa/authorize.json", body, result -> (JSONObject) result, new Api.Callback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                setBusy(false);
                JSONObject user = result.optJSONObject("user");
                finishSignIn(result.optString("token"), user == null ? null : user.toString());
            }

            @Override
            public void onError(ApiException error) {
                setBusy(false);
                passcodeLayout.setError(error.getMessage());
            }
        });
    }

    private void finishSignIn(String token, String userJson) {
        server.token = token;
        server.userJson = userJson;
        server.bookId = null;
        server.bookName = null;
        ServerStore.get(this).update(server);

        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setBusy(boolean busy) {
        progress.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
        signInButton.setEnabled(!busy);
    }

    private static String text(TextInputEditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }
}
