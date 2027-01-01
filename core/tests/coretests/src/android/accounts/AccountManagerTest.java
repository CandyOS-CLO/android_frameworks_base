/*
 * Copyright (C) 2027 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package android.accounts;

import static com.google.common.truth.Truth.assertThat;

import static org.junit.Assert.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.withSettings;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SmallTest;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;

import java.lang.ref.WeakReference;

/** Tests for {@link AccountManager}. */
@SmallTest
@RunWith(AndroidJUnit4.class)
public class AccountManagerTest {
    private static final Account ACCOUNT = new Account("name", "type");
    private static final int GC_ATTEMPTS = 50;
    private static final long GC_WAIT_MS = 20;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Intent mIntent = new Intent("sign_in");

    private IAccountManager mService;
    private AccountManager mAccountManager;

    @Before
    public void setUp() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        mService = mock(IAccountManager.class);
        mAccountManager = new AccountManager(context, mService, mHandler);
    }

    @Test
    public void testAddAccount_done_releasesActivity() throws Exception {
        final WeakReference<Activity> activity = new WeakReference<>(createActivity());
        addAccount(activity.get());
        // Like the other process, keep the response while the activity goes away.
        final IAccountManagerResponse response = captureAddAccountResponse();

        response.onResult(createAccountResult());

        assertCleared(activity);
        assertThat(response).isNotNull();
    }

    @Test
    public void testAddAccount_error_releasesActivity() throws Exception {
        final WeakReference<Activity> activity = new WeakReference<>(createActivity());
        addAccount(activity.get());
        final IAccountManagerResponse response = captureAddAccountResponse();

        response.onError(AccountManager.ERROR_CODE_NETWORK_ERROR, "error");

        assertCleared(activity);
        assertThat(response).isNotNull();
    }

    @Test
    public void testAddAccount_canceled_releasesActivity() throws Exception {
        final WeakReference<Activity> activity = new WeakReference<>(createActivity());
        addAccount(activity.get()).cancel(true /* mayInterruptIfRunning */);
        final IAccountManagerResponse response = captureAddAccountResponse();

        assertCleared(activity);
        assertThat(response).isNotNull();
    }

    @Test
    public void testAddAccount_intentThenResult_startsActivityAndCompletes() throws Exception {
        final Activity activity = mock(Activity.class);
        final AccountManagerFuture<Bundle> future = addAccount(activity);
        final IAccountManagerResponse response = captureAddAccountResponse();

        response.onResult(createIntentResult());

        verify(activity).startActivity(mIntent);
        assertThat(future.isDone()).isFalse();

        response.onResult(createAccountResult());

        assertThat(future.getResult().getString(AccountManager.KEY_ACCOUNT_NAME))
                .isEqualTo(ACCOUNT.name);
    }

    @Test
    public void testAddAccount_intentAfterCancel_doesNotStartActivity() throws Exception {
        final Activity activity = mock(Activity.class);
        final AccountManagerFuture<Bundle> future = addAccount(activity);
        final IAccountManagerResponse response = captureAddAccountResponse();

        future.cancel(true /* mayInterruptIfRunning */);
        response.onResult(createIntentResult());

        verify(activity, never()).startActivity(any());
        assertThrows(OperationCanceledException.class, future::getResult);
    }

    @Test
    public void testHasFeatures_done_releasesCallback() throws Exception {
        final WeakReference<AccountManagerCallback<Boolean>> callback =
                new WeakReference<>(createCallback());
        mAccountManager.hasFeatures(ACCOUNT, new String[0], callback.get(), mHandler);
        final IAccountManagerResponse response = captureHasFeaturesResponse();
        final Bundle result = new Bundle();
        result.putBoolean(AccountManager.KEY_BOOLEAN_RESULT, true);

        response.onResult(result);

        // Let the callback run, as the handler holds on to it until then.
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        assertCleared(callback);
        assertThat(response).isNotNull();
    }

    private AccountManagerFuture<Bundle> addAccount(Activity activity) {
        return mAccountManager.addAccount(ACCOUNT.type, null /* authTokenType */,
                null /* requiredFeatures */, null /* addAccountOptions */, activity,
                null /* callback */, mHandler);
    }

    private IAccountManagerResponse captureAddAccountResponse() throws Exception {
        final ArgumentCaptor<IAccountManagerResponse> response =
                ArgumentCaptor.forClass(IAccountManagerResponse.class);
        verify(mService).addAccount(response.capture(), any(), any(), any(), anyBoolean(), any());
        return response.getValue();
    }

    private IAccountManagerResponse captureHasFeaturesResponse() throws Exception {
        final ArgumentCaptor<IAccountManagerResponse> response =
                ArgumentCaptor.forClass(IAccountManagerResponse.class);
        verify(mService).hasFeatures(response.capture(), any(), any(), anyInt(), any());
        return response.getValue();
    }

    private Bundle createIntentResult() {
        final Bundle result = new Bundle();
        result.putParcelable(AccountManager.KEY_INTENT, mIntent);
        return result;
    }

    private static Bundle createAccountResult() {
        final Bundle result = new Bundle();
        result.putString(AccountManager.KEY_ACCOUNT_NAME, ACCOUNT.name);
        result.putString(AccountManager.KEY_ACCOUNT_TYPE, ACCOUNT.type);
        return result;
    }

    private static Activity createActivity() {
        return mock(Activity.class, withSettings().stubOnly());
    }

    private static AccountManagerCallback<Boolean> createCallback() {
        // Capture an object so that each call returns a new instance.
        final Object owner = new Object();
        return future -> owner.hashCode();
    }

    private static void assertCleared(WeakReference<?> reference) throws Exception {
        for (int i = 0; i < GC_ATTEMPTS && reference.get() != null; i++) {
            Runtime.getRuntime().gc();
            Thread.sleep(GC_WAIT_MS);
        }
        assertThat(reference.get()).isNull();
    }
}
