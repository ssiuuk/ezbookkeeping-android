package com.ssiuuk.ezbookkeeping;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.Direction;
import androidx.test.uiautomator.StaleObjectException;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import com.ssiuuk.ezbookkeeping.data.PaymentNotification;
import com.ssiuuk.ezbookkeeping.data.PendingPayments;
import com.ssiuuk.ezbookkeeping.data.ServerStore;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.util.regex.Pattern;

/**
 * Walks through the main screens against a seeded test server and saves a screenshot of each,
 * so changes to the app can be reviewed without a phone. CI pulls the pictures from the emulator.
 */
@RunWith(AndroidJUnit4.class)
public class ScreenshotTest {
    private static final String SCREENS = "/sdcard/Download/ezb-screens";
    private static final long TIMEOUT = 20000;

    private UiDevice device;
    private String packageName;

    @Test
    public void tourOfTheApp() throws Exception {
        Bundle arguments = InstrumentationRegistry.getArguments();
        String serverUrl = arguments.getString("serverUrl", "http://10.0.2.2:8080");
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        packageName = context.getPackageName();
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        device.executeShellCommand("mkdir -p " + SCREENS);

        try {
            Intent intent = context.getPackageManager().getLaunchIntentForPackage(packageName);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            context.startActivity(intent);

            find(By.res(packageName, "server_address"));
            shot("01-welcome");
            type(By.res(packageName, "server_address"), serverUrl);
            type(By.res(packageName, "server_name"), "Home");
            // the keyboard's Go key connects, so the test doesn't depend on the keyboard leaving the button visible
            tap(By.res(packageName, "server_name"));
            device.pressEnter();

            // checking the server can take a while on a fresh emulator; only fall back while the form is still showing
            if (!device.wait(Until.hasObject(By.res(packageName, "login_name")), 20000)
                    && device.hasObject(By.res(packageName, "server_address"))) {
                hideKeyboard();
                tapBelowKeyboard(By.res(packageName, "connect_button"));
            }

            find(By.res(packageName, "login_name"));
            // the test server signs in through a stand-in OpenID Connect provider named Pocket ID
            find(By.res(packageName, "oauth2_sign_in_button").text("Sign in with Pocket ID"));
            shot("02-sign-in");

            // its user has the same email as the demo account, so the first time the account's password links them
            tap(By.res(packageName, "oauth2_sign_in_button"));
            waitThroughBrowser(By.res(packageName, "link_password"));
            find(By.res(packageName, "link_description").textContains("Pocket ID matches the account demo"));
            hideKeyboard();
            settle();
            shot("02a-link-pocket-id");
            type(By.res(packageName, "link_password"), "demo123456");
            hideKeyboard();
            tapBelowKeyboard(By.res(packageName, "sign_in_button"));
            find(By.res(packageName, "bottom_nav"));

            // after that, the provider alone signs in
            signOutForTest(context);
            find(By.res(packageName, "oauth2_sign_in_button")).click();
            waitThroughBrowser(By.res(packageName, "bottom_nav"));
            signOutForTest(context);
            find(By.res(packageName, "login_name"));
            type(By.res(packageName, "login_name"), "demo");
            type(By.res(packageName, "password"), "demo123456");
            hideKeyboard();
            tapBelowKeyboard(By.res(packageName, "sign_in_button"));

            find(By.res(packageName, "bottom_nav"));
            find(By.textContains("Weekly shop"));
            settle();
            shot("03-overview");

            tap(By.res(packageName, "nav_transactions"));
            find(By.textContains("Dinner with friends"));
            settle();
            shot("04-transactions");

            tap(By.res(packageName, "nav_accounts"));
            find(By.text("Savings"));
            settle();
            shot("05-accounts");

            tap(By.res(packageName, "nav_more"));
            find(By.text("Reports"));
            shot("06-more");

            tap(By.res(packageName, "nav_overview"));
            tap(By.res(packageName, "fab"));
            find(By.res(packageName, "amount"));
            // the test server has a shared "Family" book, so the book field is offered
            find(By.res(packageName, "book"));

            // the amount is typed on the app's number pad, sums included: the result shows under the field, and OK puts it in place
            for (String key : new String[] {"key_open", "key_1", "key_0", "key_plus", "key_2", "key_point", "key_5", "key_close"}) {
                tap(By.res(packageName, key));
            }

            find(By.res(packageName, "amount").text("(10+2.5)"));
            find(By.text("= 12.50"));
            settle();
            shot("07-add-transaction");
            tap(By.res(packageName, "key_ok"));
            find(By.res(packageName, "amount").text("12.50"));
            hideKeyboard();
            tap(By.res(packageName, "category"));
            find(By.text("Restaurants"));
            settle();
            shot("08-choose-category");
            tap(By.text("Restaurants"));

            tap(By.res(packageName, "account"));
            find(By.text("Credit cards"));
            settle();
            shot("09-choose-account");
            tap(By.text("Credit card"));

            scrollTo(By.res(packageName, "project")).click();
            tap(By.text("Holiday"));
            find(By.res(packageName, "project").text("Holiday"));

            scrollTo(By.res(packageName, "merchant")).click();
            tap(By.text("Add a merchant"));
            type(By.clazz("android.widget.EditText").focused(true), "Corner Café");
            tap(By.text("Add"));
            find(By.res(packageName, "merchant").text("Corner Café"));

            scrollTo(By.res(packageName, "comment")).setText("Lunch");
            hideKeyboard();
            settle();
            shot("10-filled-transaction");
            scrollTo(By.res(packageName, "save_button")).click();

            find(By.textContains("Lunch"));
            settle();
            shot("11-overview-after-adding");

            tap(By.textContains("Lunch"));
            find(By.res(packageName, "merchant").text("Corner Café"));
            scrollTo(By.res(packageName, "project").text("Holiday"));
            settle();
            shot("12-edit-transaction");
            // a saved transaction can be moved to the family book
            scrollTo(By.res(packageName, "book"));
            device.pressBack();

            // a shop doesn't replace the account a new transaction was started from
            tap(By.res(packageName, "nav_accounts"));
            tap(By.text("Savings"));
            tap(By.res(packageName, "fab"));
            find(By.res(packageName, "amount"));
            hideKeyboard();
            find(By.res(packageName, "account").text("Savings"));
            scrollTo(By.res(packageName, "merchant")).click();
            tap(By.text("Corner Café"));
            find(By.res(packageName, "merchant").text("Corner Café"));
            find(By.res(packageName, "scroll")).scroll(Direction.UP, 1.0f);
            find(By.res(packageName, "account").text("Savings"));
            backTo(By.res(packageName, "nav_overview")).click();

            // a new expense in the same category starts with the account used last time
            tap(By.res(packageName, "fab"));
            find(By.res(packageName, "amount"));
            hideKeyboard();
            tap(By.res(packageName, "category"));
            tap(By.text("Restaurants"));
            find(By.res(packageName, "account").text("Credit card"));
            settle();
            shot("13-remembered-account");

            // a new category can be added to a group straight from the category list
            tap(By.res(packageName, "category"));
            scrollSheetTo("Choose a category", By.text("Add a category")).click();
            tap(By.text("Food"));
            type(By.clazz("android.widget.EditText").focused(true), "Bakery");
            tap(By.text("Add"));
            find(By.res(packageName, "category").textContains("Bakery"));

            // a Google Wallet purchase waits under To review, with the shop's last category and that category's account
            PendingPayments.add(context, PaymentNotification.parse("Corner Café", "$18.20 with Visa •••• 1234"), System.currentTimeMillis(), "test", "test");
            backTo(By.res(packageName, "review_card"));
            find(By.text("1 purchase to review"));
            settle();
            shot("14-to-review");
            find(By.res(packageName, "review_list")).findObject(By.text("Corner Café")).click();
            find(By.res(packageName, "category").textContains("Restaurants"));
            find(By.res(packageName, "account").text("Credit card"));
            find(By.res(packageName, "amount").text("18.20"));
            settle();
            shot("15-review-purchase");
            scrollTo(By.res(packageName, "merchant").text("Corner Café"));
            scrollTo(By.res(packageName, "save_button")).click();

            if (!device.wait(Until.gone(By.res(packageName, "review_card")), TIMEOUT)) {
                throw new AssertionError("The saved purchase is still waiting for review");
            }

            tap(By.res(packageName, "action_settings"));
            find(By.text("Theme"));
            shot("16-settings");
            device.pressBack();

            tap(By.res(packageName, "nav_more"));
            tap(By.text("Reports"));
            device.wait(Until.hasObject(By.pkg(packageName).clazz("android.webkit.WebView")), TIMEOUT);
            // the web app is a large bundle, so give it time to start and draw the report
            device.wait(Until.hasObject(By.pkg(packageName).textContains("Expense")), TIMEOUT);
            Thread.sleep(3000);
            shot("17-web-reports");

            for (int i = 0; i < 5 && !device.hasObject(By.res(packageName, "bottom_nav")); i++) {
                // a system "isn't responding" dialog would swallow the back press
                dismissSystemDialogs();
                device.pressBack();
                device.waitForIdle();
                Thread.sleep(1000);
            }

            // switch to dark through the app's own setting; changing the system night mode restarts Play services on the emulator
            tap(By.res(packageName, "action_settings"));
            tap(By.text("Theme"));
            tap(By.text("Dark"));
            find(By.text("Theme"));
            settle();
            shot("18-settings-dark");
            backTo(By.res(packageName, "nav_overview"));

            tap(By.res(packageName, "nav_overview"));
            // the purchases saved above are now the latest transactions
            find(By.textContains("Lunch"));
            settle();
            shot("19-overview-dark");

            // move the lunch to the family book, where the category and card have the same names
            tap(By.textContains("Lunch"));
            find(By.res(packageName, "merchant").text("Corner Café"));
            scrollTo(By.res(packageName, "book")).click();
            tap(By.text("Family"));
            tap(By.text("Change"));
            find(By.res(packageName, "category").textContains("Restaurants"));
            // a shared account shows its owner, as in "Credit card (Alex)"
            find(By.res(packageName, "account").textStartsWith("Credit card"));
            settle();
            shot("20-move-to-family");
            scrollTo(By.res(packageName, "save_button")).click();

            if (!device.wait(Until.gone(By.textContains("Lunch")), TIMEOUT)) {
                throw new AssertionError("The moved transaction is still in my book");
            }

            // without a connection a new entry is kept on the phone and listed as waiting, next to what the server last showed
            setNetwork(false);

            try {
                tap(By.res(packageName, "fab"));
                find(By.res(packageName, "amount"));
                type(By.res(packageName, "amount"), "4.80");
                hideKeyboard();
                tap(By.res(packageName, "category"));
                tap(By.text("Restaurants"));
                scrollTo(By.res(packageName, "comment")).setText("Coffee on the train");
                hideKeyboard();
                scrollTo(By.res(packageName, "save_button")).click();
                find(By.res(packageName, "offline_note"));
                find(By.res(packageName, "sync_list").hasDescendant(By.textContains("Coffee on the train")));
                settle();
                shot("21-offline-entry");
            } finally {
                setNetwork(true);
            }

            // once the server can be reached again the entry is sent by itself and the waiting card goes
            if (!device.wait(Until.gone(By.res(packageName, "sync_card")), 90000)) {
                throw new AssertionError("The entry saved offline was not sent when the connection came back");
            }

            find(By.res(packageName, "recent_list").hasDescendant(By.textContains("Coffee on the train")));

            if (device.hasObject(By.res(packageName, "offline_note"))) {
                throw new AssertionError("The offline note is still showing after the connection came back");
            }

            settle();
            shot("22-offline-entry-sent");

            // the app in Simplified Chinese, chosen in its own settings
            tap(By.res(packageName, "action_settings"));
            tap(By.text("Language"));
            scrollDialogTo(By.text("简体中文")).click();
            find(By.text("语言"));
            settle();
            shot("23-settings-chinese");
            backTo(By.res(packageName, "nav_overview")).click();
            find(By.text("本月"));
            settle();
            shot("24-overview-chinese");

            // the Spending widget on the home screen, added at its default size of four columns by two rows
            AppWidgetManager widgets = AppWidgetManager.getInstance(context);

            if (widgets.isRequestPinAppWidgetSupported()) {
                widgets.requestPinAppWidget(new ComponentName(context, SpendingWidget.class), null, null);
                tap(By.clickable(true).text(Pattern.compile("(?i)add( to home screen)?")));
                device.pressHome();
                // the widget follows the app's language and shows this month's spending once it has loaded
                find(By.res(packageName, "label").textStartsWith("本月"));
                device.wait(Until.gone(By.res(packageName, "spent").text("…")), TIMEOUT);
                // two rows tall, so the launcher must pick the layout with the other figures, not the one-row one
                find(By.res(packageName, "stat1"));
                settle();
                shot("25-widget");
            }
        } catch (Throwable error) {
            shot("99-failure");
            device.dumpWindowHierarchy(new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalCacheDir(), "hierarchy.xml"));
            device.executeShellCommand("cp " + new File(context.getExternalCacheDir(), "hierarchy.xml").getAbsolutePath() + " " + SCREENS + "/99-hierarchy.xml");
            throw error;
        }
    }

    /** Forgets the sign-in and opens the sign-in screen again, as signing out does. */
    private void signOutForTest(Context context) {
        ServerStore store = ServerStore.get(context);
        store.signOut(store.getActiveServer());
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(packageName);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
        find(By.res(packageName, "oauth2_sign_in_button"));
    }

    /**
     * Waits for the app to come back from the provider's page in the browser tab, passing the browser's
     * first-run screens and its "open in the app?" question on the way.
     */
    private UiObject2 waitThroughBrowser(BySelector selector) {
        Pattern browserButtons = Pattern.compile("Accept & continue|Use without an account|No thanks|No, thanks|Continue|Open|Open app|Allow|Got it", Pattern.CASE_INSENSITIVE);
        long deadline = System.currentTimeMillis() + 90000;

        while (System.currentTimeMillis() < deadline) {
            UiObject2 found = device.wait(Until.findObject(selector), 3000);

            if (found != null) {
                return found;
            }

            if (!packageName.equals(device.getCurrentPackageName())) {
                UiObject2 button = device.findObject(By.text(browserButtons).clickable(true));

                if (button == null) {
                    button = device.findObject(By.text(browserButtons));
                }

                if (button != null) {
                    try {
                        button.click();
                    } catch (StaleObjectException e) {
                        // the page moved on by itself
                    }
                }
            }
        }

        return find(selector);
    }

    /** Turns Wi-Fi and mobile data off or on, as when the phone loses its connection. */
    private void setNetwork(boolean on) throws IOException, InterruptedException {
        device.executeShellCommand("svc wifi " + (on ? "enable" : "disable"));
        device.executeShellCommand("svc data " + (on ? "enable" : "disable"));
        Thread.sleep(3000);
    }

    /** Presses back until the selector shows, since the first press may only close the keyboard. */
    private UiObject2 backTo(BySelector selector) {
        for (int i = 0; i < 3; i++) {
            dismissSystemDialogs();
            UiObject2 found = device.findObject(selector);

            if (found != null) {
                return found;
            }

            if (packageName.equals(device.getCurrentPackageName())) {
                device.pressBack();
            } else {
                // a dialog took a press meant for the app, or one press too many left it; bring it back as it was
                Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
                Intent intent = context.getPackageManager().getLaunchIntentForPackage(packageName);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
            }

            found = device.wait(Until.findObject(selector), 3000);

            if (found != null) {
                return found;
            }
        }

        return find(selector);
    }

    /** Scrolls the list of a single-choice dialog, such as the language list, until the selector shows. */
    private UiObject2 scrollDialogTo(BySelector selector) {
        UiObject2 found = device.wait(Until.findObject(selector), 3000);

        for (int i = 0; i < 6 && found == null; i++) {
            find(By.scrollable(true)).scroll(Direction.DOWN, 0.8f);
            device.waitForIdle();
            found = device.findObject(selector);
        }

        if (found == null) {
            throw new AssertionError("Not found in the dialog: " + selector);
        }

        return found;
    }

    /** Scrolls the list in the choice sheet with the given title until the selector shows. */
    private UiObject2 scrollSheetTo(String title, BySelector selector) {
        find(By.text(title));
        UiObject2 found = device.findObject(selector);

        for (int i = 0; i < 6 && (found == null || found.getVisibleBounds().height() < 20); i++) {
            // a short list fits on screen and isn't scrollable at all
            UiObject2 sheet = device.findObject(By.scrollable(true).hasDescendant(By.text(title)));

            if (sheet == null) {
                break;
            }

            sheet.scroll(Direction.DOWN, 0.6f);
            device.waitForIdle();
            found = device.findObject(selector);
        }

        if (found == null) {
            throw new AssertionError("Not found in the sheet: " + selector);
        }

        return found;
    }

    /** Scrolls the form until the field is on screen, since the add screen is taller than the phone. */
    private UiObject2 scrollTo(BySelector selector) {
        UiObject2 scroll = find(By.res(packageName, "scroll"));
        UiObject2 found = device.findObject(selector);

        for (int i = 0; i < 6 && (found == null || found.getVisibleBounds().height() < 20); i++) {
            // the keyboard can open after hideKeyboard looked for it, and a swipe starting on it types instead of scrolling
            if (device.hasObject(By.pkg("com.google.android.inputmethod.latin"))) {
                device.pressBack();
                device.waitForIdle();
            }

            // likewise the number pad
            closeNumberPad();

            try {
                scroll.scroll(Direction.DOWN, 0.6f);
            } catch (StaleObjectException e) {
                // a system dialog over the app makes the scroll view stale; close it and look again
                dismissSystemDialogs();
                scroll = find(By.res(packageName, "scroll"));
            }

            device.waitForIdle();
            found = device.findObject(selector);
        }

        if (found == null) {
            throw new AssertionError("Not found on screen: " + selector);
        }

        return found;
    }

    // fields in a dialog can be rebuilt while it opens, so look the field up again if it goes stale
    private void type(BySelector selector, String text) {
        for (int attempt = 1; ; attempt++) {
            try {
                find(selector).setText(text);
                return;
            } catch (StaleObjectException e) {
                if (attempt == 3) {
                    throw e;
                }
                device.waitForIdle();
            }
        }
    }

    /** Clicks what the selector finds, finding it again if the screen redrew it in between. */
    private void tap(BySelector selector) {
        for (int attempt = 1; ; attempt++) {
            try {
                find(selector).click();
                return;
            } catch (StaleObjectException e) {
                if (attempt == 3) {
                    throw e;
                }

                device.waitForIdle();
            }
        }
    }

    private UiObject2 find(BySelector selector) {
        long deadline = System.currentTimeMillis() + TIMEOUT;

        while (System.currentTimeMillis() < deadline) {
            UiObject2 object = device.wait(Until.findObject(selector), 2000);

            if (object != null) {
                return object;
            }

            dismissSystemDialogs();
        }

        throw new AssertionError("Not found on screen: " + selector);
    }

    /** A freshly booted emulator sometimes shows "Pixel Launcher isn't responding" over the app; keep waiting. */
    private void dismissSystemDialogs() {
        UiObject2 wait = device.findObject(By.res("android", "aerr_wait"));

        if (wait != null) {
            wait.click();
            device.waitForIdle();
        }
    }

    // Pressing back with no keyboard showing would leave the screen, so only press it when one is up.
    // the keyboard can open after hideKeyboard looked for it and cover a button at the bottom of the form
    private void tapBelowKeyboard(BySelector selector) {
        // the keyboard can also come back after being closed, so keep closing it (or scroll the form) a few times
        for (int i = 0; i < 4 && !device.wait(Until.hasObject(selector), 3000); i++) {
            if (device.hasObject(By.pkg("com.google.android.inputmethod.latin"))) {
                device.pressBack();
            } else {
                UiObject2 scroll = device.findObject(By.res(packageName, "scroll"));

                if (scroll != null) {
                    scroll.scroll(Direction.DOWN, 0.6f);
                }
            }

            device.waitForIdle();
        }

        tap(selector);
    }

    private void hideKeyboard() throws IOException, InterruptedException {
        device.waitForIdle();
        String state = device.executeShellCommand("dumpsys input_method");

        boolean shown = state.contains("mInputShown=true")
                || state.contains("isInputViewShown=true")
                || device.hasObject(By.pkg("com.google.android.inputmethod.latin"));

        if (shown) {
            device.pressBack();
            device.waitForIdle();
        }

        closeNumberPad();
    }

    /** Closes the amount fields' number pad if it is open, as OK would. */
    private void closeNumberPad() {
        UiObject2 ok = device.findObject(By.res(packageName, "key_ok"));

        if (ok != null) {
            try {
                ok.click();
            } catch (StaleObjectException e) {
                // already gone
            }

            device.waitForIdle();
        }
    }

    private void settle() throws InterruptedException {
        device.waitForIdle();
        Thread.sleep(1500);
    }

    private void shot(String name) throws IOException {
        device.executeShellCommand("screencap -p " + SCREENS + "/" + name + ".png");
    }
}
