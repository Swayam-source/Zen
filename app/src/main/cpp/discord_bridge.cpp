#include <jni.h>
#include <android/log.h>
#include <string>
#include <memory>
#include <mutex>
#include <cstdint>

#define LOG_TAG "ZenDiscordJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#if __has_include("discordpp.h") && DISCORD_SDK_LINKED
#define DISCORDPP_IMPLEMENTATION
#include "discordpp.h"
#define HAS_DISCORD_SOCIAL_SDK 1
#else
#define HAS_DISCORD_SOCIAL_SDK 0
#endif

namespace {

std::mutex g_sdk_mutex;
uint64_t g_application_id = 0;
bool g_initialized = false;
bool g_is_ready = false;
std::string g_current_token;

std::string JStringToStdString(JNIEnv* env, jstring jStr) {
    if (jStr == nullptr) return "";
    const char* raw = env->GetStringUTFChars(jStr, nullptr);
    if (raw == nullptr) return "";
    std::string result(raw);
    env->ReleaseStringUTFChars(jStr, raw);
    return result;
}

#if HAS_DISCORD_SOCIAL_SDK
std::shared_ptr<discordpp::Client> g_discord_client = nullptr;
bool g_has_pending_activity = false;
discordpp::Activity g_pending_activity{};

void SendPendingActivityLocked() {
    if (!g_discord_client || !g_is_ready || !g_has_pending_activity) return;
    g_discord_client->UpdateRichPresence(
        g_pending_activity,
        [](discordpp::ClientResult result) {
            if (result.Successful()) {
                LOGI("Discord Rich Presence updated successfully");
            } else {
                LOGE("Discord UpdateRichPresence error: %s", result.Error().c_str());
            }
        });
}
#endif

} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_data_discord_DiscordNative_nativeIsSdkLoaded(
        JNIEnv* /*env*/,
        jobject /*thiz*/) {
#if HAS_DISCORD_SOCIAL_SDK
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_data_discord_DiscordNative_nativeInit(
        JNIEnv* /*env*/,
        jobject /*thiz*/,
        jlong applicationId) {
    std::lock_guard<std::mutex> lock(g_sdk_mutex);
    if (applicationId <= 0) return JNI_FALSE;
    g_application_id = static_cast<uint64_t>(applicationId);

#if HAS_DISCORD_SOCIAL_SDK
    if (!g_discord_client) {
        g_discord_client = std::make_shared<discordpp::Client>();
        g_discord_client->SetStatusChangedCallback(
            [](discordpp::Client::Status status,
               discordpp::Client::Error error,
               int32_t errorDetail) {
                LOGI("Discord SDK status=%d error=%d detail=%d",
                     static_cast<int>(status),
                     static_cast<int>(error),
                     errorDetail);
                std::lock_guard<std::mutex> cbLock(g_sdk_mutex);
                if (status == discordpp::Client::Status::Ready) {
                    g_is_ready = true;
                    SendPendingActivityLocked();
                } else if (status == discordpp::Client::Status::Disconnected ||
                           status == discordpp::Client::Status::Disconnecting) {
                    g_is_ready = false;
                }
            });
    }
    g_discord_client->SetApplicationId(g_application_id);
    g_initialized = true;
    return JNI_TRUE;
#else
    g_initialized = true;
    return JNI_TRUE;
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_data_discord_DiscordNative_nativeUpdateToken(
        JNIEnv* env,
        jobject /*thiz*/,
        jstring accessToken) {
    std::lock_guard<std::mutex> lock(g_sdk_mutex);
    std::string token = JStringToStdString(env, accessToken);
    if (token.empty()) return JNI_FALSE;

#if HAS_DISCORD_SOCIAL_SDK
    if (!g_discord_client) return JNI_FALSE;
    if (token == g_current_token && g_is_ready) {
        return JNI_TRUE;
    }
    g_current_token = token;
    g_is_ready = false;
    g_discord_client->UpdateToken(
        discordpp::AuthorizationTokenType::Bearer,
        token,
        [](discordpp::ClientResult result) {
            if (result.Successful()) {
                LOGI("Discord UpdateToken succeeded, connecting...");
                std::lock_guard<std::mutex> cbLock(g_sdk_mutex);
                if (g_discord_client) g_discord_client->Connect();
            } else {
                LOGE("Discord UpdateToken failed: %s", result.Error().c_str());
            }
        });
    return JNI_TRUE;
#else
    return JNI_TRUE;
#endif
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_data_discord_DiscordNative_nativeRunCallbacks(
        JNIEnv* /*env*/,
        jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(g_sdk_mutex);
#if HAS_DISCORD_SOCIAL_SDK
    if (g_initialized) discordpp::RunCallbacks();
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_music_bitchord_data_discord_DiscordNative_nativeUpdateRichPresence(
        JNIEnv* env,
        jobject /*thiz*/,
        jstring activityName,
        jstring activityType,
        jstring title,
        jstring artist,
        jstring album,
        jstring artworkUrl,
        jlong startTimestampSec,
        jlong endTimestampSec) {
    std::lock_guard<std::mutex> lock(g_sdk_mutex);
    std::string customAppName = JStringToStdString(env, activityName);
    std::string kind = JStringToStdString(env, activityType);
    std::string trackTitle = JStringToStdString(env, title);
    std::string trackArtist = JStringToStdString(env, artist);
    std::string trackAlbum = JStringToStdString(env, album);
    std::string coverUrl = JStringToStdString(env, artworkUrl);

    if (trackTitle.empty()) return JNI_FALSE;
    if (customAppName.empty()) customAppName = "Zen";

#if HAS_DISCORD_SOCIAL_SDK
    if (!g_discord_client || !g_initialized) return JNI_FALSE;

    discordpp::Activity activity{};
    if (kind == "playing") {
        activity.SetType(discordpp::ActivityTypes::Playing);
    } else if (kind == "watching") {
        activity.SetType(discordpp::ActivityTypes::Watching);
    } else if (kind == "competing") {
        activity.SetType(discordpp::ActivityTypes::Competing);
    } else {
        activity.SetType(discordpp::ActivityTypes::Listening);
    }

    activity.SetName(customAppName);
    activity.SetDetails(trackTitle);
    if (!trackArtist.empty()) activity.SetState(trackArtist);

    discordpp::ActivityAssets assets{};
    if (!coverUrl.empty()) assets.SetLargeImage(coverUrl);
    if (!trackAlbum.empty()) assets.SetLargeText(trackAlbum);
    activity.SetAssets(assets);

    if (startTimestampSec > 0) {
        discordpp::ActivityTimestamps timestamps{};
        timestamps.SetStart(static_cast<uint64_t>(startTimestampSec));
        if (endTimestampSec > startTimestampSec) {
            timestamps.SetEnd(static_cast<uint64_t>(endTimestampSec));
        }
        activity.SetTimestamps(timestamps);
    }

    g_pending_activity = std::move(activity);
    g_has_pending_activity = true;
    if (g_is_ready) {
        SendPendingActivityLocked();
    }
    return JNI_TRUE;
#else
    return JNI_TRUE;
#endif
}

JNIEXPORT void JNICALL
Java_com_music_bitchord_data_discord_DiscordNative_nativeClearRichPresence(
        JNIEnv* /*env*/,
        jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(g_sdk_mutex);
#if HAS_DISCORD_SOCIAL_SDK
    g_has_pending_activity = false;
    if (g_discord_client && g_initialized && g_is_ready) {
        g_discord_client->ClearRichPresence();
    }
#endif
}

} // extern "C"
