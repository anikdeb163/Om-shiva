package com.example.ui.auth

import android.app.Activity
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

object PhoneAuthHelper {

    fun formatBdPhoneNumber(raw: String): String {
        val cleaned = raw.trim().replace(" ", "").replace("-", "")
        return when {
            cleaned.startsWith("+") -> cleaned
            cleaned.startsWith("880") && cleaned.length >= 13 -> "+$cleaned"
            cleaned.startsWith("01") && cleaned.length == 11 -> "+88$cleaned"
            cleaned.startsWith("1") && cleaned.length == 10 -> "+880$cleaned"
            else -> "+880${cleaned.trimStart('0')}"
        }
    }

    fun startVerification(
        activity: Activity,
        rawPhone: String,
        resendToken: PhoneAuthProvider.ForceResendingToken? = null,
        onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken?) -> Unit,
        onAutoVerified: (PhoneAuthCredential) -> Unit,
        onError: (String) -> Unit
    ) {
        val formatted = formatBdPhoneNumber(rawPhone)
        if (!formatted.startsWith("+") || formatted.length < 11) {
            onError("সঠিক মোবাইল নম্বর দিন (যেমন: 017XXXXXXXX বা +88017XXXXXXXX)।")
            return
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onAutoVerified(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                onError(mapFirebaseAuthError(e))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(verificationId, token)
            }
        }

        val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(formatted)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (resendToken != null) {
            builder.setForceResendingToken(resendToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    fun buildCredential(verificationId: String, smsCode: String): PhoneAuthCredential {
        return PhoneAuthProvider.getCredential(verificationId.trim(), smsCode.trim())
    }

    fun mapFirebaseAuthError(error: Throwable?): String {
        return when (error) {
            is FirebaseAuthUserCollisionException ->
                "এই অ্যাকাউন্ট / ইমেইল / ফোন নম্বরটি ইতিমধ্যেই অন্য একটি প্রোফাইলের সাথে যুক্ত রয়েছে। অনুগ্রহ করে মূল অ্যাকাউন্ট দিয়ে লগইন করুন।"
            is FirebaseAuthWeakPasswordException ->
                "পাসওয়ার্ডটি অত্যন্ত দুর্বল! কমপক্ষে ৬ অক্ষরের শক্তিশালী পাসওয়ার্ড দিন।"
            is FirebaseAuthInvalidCredentialsException ->
                "প্রদত্ত ইমেইল, পাসওয়ার্ড অথবা OTP কোডটি সঠিক নয়।"
            is FirebaseAuthInvalidUserException ->
                "এই ইমেইলে কোনো নিবন্ধিত অ্যাকাউন্ট পাওয়া যায়নি।"
            is FirebaseTooManyRequestsException ->
                "অতিরিক্ত প্রচেষ্টার কারণে সাময়িকভাবে ব্লক করা হয়েছে। কিছুক্ষণ পর আবার চেষ্টা করুন।"
            is FirebaseNetworkException ->
                "ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না। অনুগ্রহ করে নেটওয়ার্ক পরীক্ষা করুন।"
            else -> error?.localizedMessage ?: "প্রমাণীকরণ ব্যর্থ হয়েছে।"
        }
    }
}
