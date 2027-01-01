package com.example

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AIResponseHandler
import com.example.ai.ConversationManager
import com.example.ai.FirebaseInitStatus
import com.example.ai.GeminiAIProvider
import com.example.ai.SpaidyAIException
import com.example.ai.SpaidyAIProvider
import com.example.ai.SpaidyAIResult
import com.example.ai.SpaidyBrain
import com.example.ai.SpaidyBrainStatus
import com.example.ai.SpaidyChatTurn
import com.example.ai.SpaidyFirebaseInitializer
import com.example.ai.configureAppCheck
import com.example.memory.ApprovedMemoryEntity
import com.example.memory.ConversationMessageEntity
import com.example.memory.SpaidyMemoryStore
import com.example.ui.animation.SpaidyCharacterController
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidyVoiceEngine
import com.example.voice.SpaidyVoiceSettings
import com.example.voice.SpaidyVoiceSnapshot
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseInitializationTest {

    @Test
    fun firebaseResources_andInitProvider_areConfiguredForSpaidyPackage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("com.spaidy.ai", context.packageName)

        val missing = SpaidyFirebaseInitializer.findMissingFirebaseResources(context)
        assertTrue("Expected no missing Firebase resources, found: $missing", missing.isEmpty())

        val appIdRes = context.resources.getIdentifier("google_app_id", "string", context.packageName)
        val projectIdRes = context.resources.getIdentifier("project_id", "string", context.packageName)
        val recaptchaRes = context.resources.getIdentifier("recaptcha_site_key", "string", context.packageName)
        assertTrue(appIdRes != 0)
        assertTrue(projectIdRes != 0)
        assertTrue(recaptchaRes != 0)
        assertEquals("gen-lang-client-0440016063", context.getString(projectIdRes))
        assertEquals("1:3520566746:android:f57185362e5f2d60f95ce3", context.getString(appIdRes))

        val providerInfo = context.packageManager.getProviderInfo(
            ComponentName(context.packageName, "com.google.firebase.provider.FirebaseInitProvider"),
            0,
        )
        assertEquals("com.spaidy.ai.firebaseinitprovider", providerInfo.authority)
        assertEquals(100, providerInfo.initOrder)
        assertTrue(providerInfo.directBootAware)
    }

    @Test
    fun ensureInitialized_isIdempotent_andAllowsFirebaseAiModelAccess() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val first = SpaidyFirebaseInitializer.ensureInitialized(context)
        assertNotNull("Expected FirebaseApp to initialize", first)

        val second = SpaidyFirebaseInitializer.ensureInitialized(context)
        assertSame("Must reuse existing default FirebaseApp instance", first, second)
        assertEquals(
            "Must never create duplicate FirebaseApp instances",
            1,
            FirebaseApp.getApps(context).size,
        )

        val status = SpaidyFirebaseInitializer.status.value
        assertTrue("Expected Ready status, got $status", status is FirebaseInitStatus.Ready)
        assertEquals("gen-lang-client-0440016063", (status as FirebaseInitStatus.Ready).projectId)

        // Verify Firebase AI Logic can access the initialized default FirebaseApp
        val model = Firebase.ai(app = first!!).generativeModel(
            modelName = GeminiAIProvider.PRIMARY_MODEL_ID,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
        )
        assertNotNull(model)
    }

    @Test
    fun configureAppCheck_persistsDebugTokenSynchronously_andMarksInstalled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testToken = "test-debug-token-spaidy-init"
        val intent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", testToken)

        configureAppCheck(context, intent)

        assertTrue(SpaidyFirebaseInitializer.isAppCheckInstalled())
        val app = FirebaseApp.getInstance()
        val prefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.${app.persistenceKey}",
            Context.MODE_PRIVATE,
        )
        assertEquals(
            testToken,
            prefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null),
        )
    }

    @Test
    fun brain_surfacesFirebaseInitFailureHonestly() = runTest {
        val memory = object : SpaidyMemoryStore {
            override val conversationHistory: Flow<List<ConversationMessageEntity>> =
                MutableStateFlow(emptyList())
            override val approvedMemories: Flow<List<ApprovedMemoryEntity>> =
                MutableStateFlow(emptyList())
            override suspend fun getRecentHistory(limit: Int): List<ConversationMessageEntity> = emptyList()
            override suspend fun getApprovedMemoryList(): List<ApprovedMemoryEntity> = emptyList()
            override suspend fun appendMessage(role: String, content: String, languageTag: String, modelUsed: String) {}
            override suspend fun clearConversationHistory() {}
            override suspend fun saveApprovedMemory(label: String, value: String) {}
            override suspend fun deleteApprovedMemory(id: Long) {}
            override suspend fun clearAllApprovedMemories() {}
        }
        val voice = object : SpaidyVoiceEngine {
            private val _snap = MutableStateFlow(SpaidyVoiceSnapshot())
            override val snapshot: StateFlow<SpaidyVoiceSnapshot> = _snap.asStateFlow()
            override fun startListening() {}
            override fun stopListening() {}
            override fun speakText(text: String) {}
            override fun stopAll() {}
            override fun clearTranscript() {}
            override fun updateSettings(settings: SpaidyVoiceSettings) {}
            override fun finishProcessing() {
                _snap.value = _snap.value.copy(sessionState = SpaidyAudioSessionState.IDLE)
            }
            override fun onHostPaused() {}
            override fun release() {}
        }
        val brain = SpaidyBrain(
            scope = backgroundScope,
            aiProvider = object : SpaidyAIProvider {
                override val primaryModelId = GeminiAIProvider.PRIMARY_MODEL_ID
                override val fallbackModelId = GeminiAIProvider.FALLBACK_MODEL_ID
                override suspend fun generateReplyStream(
                    prompt: String,
                    history: List<SpaidyChatTurn>,
                    systemInstruction: String,
                    onDelta: (String) -> Unit,
                ): SpaidyAIResult = throw SpaidyAIException.FirebaseNotInitialized()
            },
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = SpaidyCharacterController(scope = backgroundScope),
            isNetworkAvailable = { true },
        )

        val expectedMsg = "Firebase configuration is missing (google_app_id)."
        brain.reportInitializationError(expectedMsg)
        assertEquals(SpaidyBrainStatus.ERROR, brain.uiState.value.status)
        assertEquals(expectedMsg, brain.uiState.value.errorMessage)
    }
}
