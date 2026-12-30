package test.voice;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.RemoteException;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.Collections;

/** Stands in for the TV's voice input. Hears the same things in the same order every time. */
public class Voice extends RecognitionService {
    private static int turn = 0;

    private static Bundle words(String text) {
        Bundle bundle = new Bundle();
        bundle.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, new ArrayList<>(Collections.singletonList(text)));
        return bundle;
    }

    @Override protected void onStartListening(Intent intent, Callback callback) {
        int now = turn++;
        ArrayList<String> likely = intent.getStringArrayListExtra("android.speech.extra.BIASING_STRINGS");
        android.util.Log.i("TestVoice", "asked to listen, turn " + now + ", names to expect " + (likely == null ? 0 : likely.size()));
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                callback.readyForSpeech(new Bundle());
                callback.beginningOfSpeech();
                if (now == 0) { callback.partialResults(words("copper")); Thread.sleep(700); Bundle two = words("search for copper ski"); two.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).add("search for copper sky"); callback.results(two); }
                // Heard something, but ends with "no match"
                else if (now == 1) { callback.partialResults(words("night fairy")); Thread.sleep(700); callback.error(SpeechRecognizer.ERROR_NO_MATCH); }
                else if (now == 2) callback.error(SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
                else callback.results(words("paper moons"));
            } catch (RemoteException | InterruptedException e) { throw new RuntimeException(e); }
        }, 1500);
    }

    @Override protected void onCancel(Callback callback) {}
    @Override protected void onStopListening(Callback callback) {}
}
