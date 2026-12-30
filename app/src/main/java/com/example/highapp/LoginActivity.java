// Sign-in and account-creation screen; successful auth opens the main app.
package com.example.highapp;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.highapp.databinding.ActivityLoginBinding;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private SupabaseClient supabase;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        supabase = SupabaseClient.getInstance(this);
        if (!SupabaseClient.isConfigured()) {
            binding.loginStatus.setText(R.string.supabase_not_configured);
        }

        // Reuse a saved session rather than showing the login form again.
        if (supabase.isSignedIn()) {
            goToMain();
            return;
        }

        binding.btnSignIn.setOnClickListener(v -> doAuth(false));
        binding.btnSignUp.setOnClickListener(v -> doAuth(true));
    }

    private void doAuth(boolean isSignUp) {
        // Validate the form, send the chosen auth request, then handle its result.
        if (!SupabaseClient.isConfigured()) {
            Toast.makeText(this, "Supabase keys missing in AppConstants.java", Toast.LENGTH_LONG).show();
            return;
        }
        String email = binding.inputEmail.getText() == null ? "" : binding.inputEmail.getText().toString().trim();
        String password = binding.inputPassword.getText() == null ? "" : binding.inputPassword.getText().toString().trim();

        if (email.isEmpty() || password.length() < 6) {
            Toast.makeText(this, R.string.auth_required, Toast.LENGTH_SHORT).show();
            return;
        }

        // Disable both actions while the asynchronous auth request is in flight.
        setBusy(true);
        SupabaseClient.ResultCallback cb = new SupabaseClient.ResultCallback() {
            @Override public void onSuccess(String body) {
                runOnUiThread(() -> {
                    setBusy(false);
                    if (!supabase.isSignedIn()) {
                        binding.loginStatus.setText(R.string.auth_confirm_email);
                        Toast.makeText(LoginActivity.this, R.string.auth_confirm_email, Toast.LENGTH_LONG).show();
                        return;
                    }
                    Toast.makeText(LoginActivity.this, R.string.auth_success, Toast.LENGTH_SHORT).show();
                    goToMain();
                });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    setBusy(false);
                    binding.loginStatus.setText(message);
                    Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
                });
            }
        };

        if (isSignUp) supabase.signUp(email, password, cb);
        else supabase.signIn(email, password, cb);
    }

    private void setBusy(boolean busy) {
        // Prevent duplicate sign-in/sign-up requests while Supabase responds.
        binding.btnSignIn.setEnabled(!busy);
        binding.btnSignUp.setEnabled(!busy);
    }

    private void goToMain() {
        // Clear the login screen from back history after successful authentication.
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
