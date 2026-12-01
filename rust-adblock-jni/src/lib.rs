use adblock::engine::Engine;
use adblock::lists::{FilterSet, ParseOptions, RuleTypes};
use adblock::request::Request;
use jni::JNIEnv;
use jni::objects::{JObject, JString};
use jni::sys::{JNI_FALSE, JNI_TRUE, jboolean, jlong, jstring};

const EASYLIST: &str = include_str!("../lists/easylist.txt");
const EASYPRIVACY: &str = include_str!("../lists/easyprivacy.txt");
const YOUTUBE_NETWORK_RULES: &str = "\
||youtube.com/get_midroll_info
||googlevideo.com/initplayback?*oad=$xmlhttprequest,domain=youtube.com
||googlevideo.com/videoplayback?*oad=$domain=youtube.com
m.youtube.com##ytm-promoted-sparkles-web-renderer
m.youtube.com##ytm-promoted-sparkles-text-search-renderer
m.youtube.com##ad-slot-renderer
m.youtube.com##ytm-companion-ad-renderer
youtube.com##ytd-ad-slot-renderer
youtube.com##ytd-in-feed-ad-layout-renderer
youtube.com##ytd-banner-promo-renderer
youtube.com###masthead-ad
";

fn build_engine(rules_lists: &[&str]) -> Engine {
    let mut filter_set = FilterSet::new(false);
    let parse_options = ParseOptions {
        rule_types: RuleTypes::All,
        ..ParseOptions::default()
    };
    for rules_text in rules_lists {
        filter_set.add_filter_list((*rules_text).to_string(), parse_options);
    }
    Engine::new_with_filter_set(filter_set)
}

fn build_cosmetic_css(engine: &Engine, url: &str) -> String {
    let resources = engine.url_cosmetic_resources(url);
    if resources.hide_selectors.is_empty() {
        return String::new();
    }
    let mut css = String::new();
    for selector in resources.hide_selectors {
        css.push_str(&selector);
        css.push_str("{display:none!important;}\n");
    }
    css
}

fn check_should_block(engine: &Engine, url: &str, source_url: &str, request_type: &str) -> bool {
    let Ok(request) = Request::new(url, source_url, request_type, "") else {
        return false;
    };
    engine.check_network_request(&request).should_block()
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_webapp_riddhiramansarkar_com_AdBlockEngine_nativeInitEngine<
    'local,
>(
    _env: JNIEnv<'local>,
    _obj: JObject<'local>,
) -> jlong {
    let engine = build_engine(&[EASYLIST, EASYPRIVACY, YOUTUBE_NETWORK_RULES]);
    Box::into_raw(Box::new(engine)) as jlong
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_webapp_riddhiramansarkar_com_AdBlockEngine_nativeShouldBlock<
    'local,
>(
    mut env: JNIEnv<'local>,
    _obj: JObject<'local>,
    engine_ptr: jlong,
    url: JString<'local>,
    source_url: JString<'local>,
    request_type: JString<'local>,
) -> jboolean {
    if engine_ptr == 0 {
        return JNI_FALSE;
    }

    let Ok(url_jstr) = env.get_string(&url) else {
        return JNI_FALSE;
    };
    let Ok(source_jstr) = env.get_string(&source_url) else {
        return JNI_FALSE;
    };
    let Ok(type_jstr) = env.get_string(&request_type) else {
        return JNI_FALSE;
    };

    let url_str = url_jstr.to_string_lossy();
    let source_str = source_jstr.to_string_lossy();
    let type_str = type_jstr.to_string_lossy();

    // SAFETY: `engine_ptr` was created by `Box::into_raw(Box::new(engine))` in `nativeInitEngine`
    // and remains valid for the lifetime of the process (or until `nativeDestroyEngine`).
    let engine = unsafe { &*(engine_ptr as *const Engine) };

    if check_should_block(engine, &url_str, &source_str, &type_str) {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

fn empty_jstring(env: &JNIEnv<'_>) -> jstring {
    env.new_string("")
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_webapp_riddhiramansarkar_com_AdBlockEngine_nativeGetCosmeticCss<
    'local,
>(
    mut env: JNIEnv<'local>,
    _obj: JObject<'local>,
    engine_ptr: jlong,
    url: JString<'local>,
) -> jstring {
    if engine_ptr == 0 {
        return empty_jstring(&env);
    }
    let Ok(url_jstr) = env.get_string(&url) else {
        return empty_jstring(&env);
    };
    let url_str = url_jstr.to_string_lossy();
    // SAFETY: `engine_ptr` was created by `Box::into_raw(Box::new(engine))` in `nativeInitEngine`.
    let engine = unsafe { &*(engine_ptr as *const Engine) };
    let css = build_cosmetic_css(engine, &url_str);
    env.new_string(css)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_webapp_riddhiramansarkar_com_AdBlockEngine_nativeDestroyEngine<
    'local,
>(
    _env: JNIEnv<'local>,
    _obj: JObject<'local>,
    engine_ptr: jlong,
) {
    if engine_ptr != 0 {
        // SAFETY: `engine_ptr` came from `Box::into_raw` and is only freed once.
        unsafe {
            drop(Box::from_raw(engine_ptr as *mut Engine));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn assert_sync<T: Sync>() {}

    #[test]
    fn engine_is_sync() {
        assert_sync::<Engine>();
    }

    #[test]
    fn easylist_blocks_known_ad_url() {
        let engine = build_engine(&[EASYLIST, EASYPRIVACY, YOUTUBE_NETWORK_RULES]);
        assert!(check_should_block(
            &engine,
            "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
            "https://example.com/",
            "script"
        ));
        assert!(!check_should_block(
            &engine,
            "https://example.com/styles/main.css",
            "https://example.com/",
            "stylesheet"
        ));
    }

    #[test]
    fn youtube_ad_network_endpoints_are_blocked_without_breaking_playback() {
        let engine = build_engine(&[EASYLIST, EASYPRIVACY, YOUTUBE_NETWORK_RULES]);
        let yt_page = "https://m.youtube.com/watch?v=dQw4w9WgXcQ";

        assert!(check_should_block(
            &engine,
            "https://m.youtube.com/youtubei/v1/player/ad_break?prettyPrint=false",
            yt_page,
            "xmlhttprequest"
        ));
        assert!(check_should_block(
            &engine,
            "https://m.youtube.com/pagead/adview?ai=123",
            yt_page,
            "image"
        ));
        assert!(check_should_block(
            &engine,
            "https://m.youtube.com/api/stats/ads?ns=yt",
            yt_page,
            "xmlhttprequest"
        ));
        assert!(check_should_block(
            &engine,
            "https://googleads.g.doubleclick.net/pagead/id",
            yt_page,
            "xmlhttprequest"
        ));
        assert!(!check_should_block(
            &engine,
            "https://m.youtube.com/youtubei/v1/player?prettyPrint=false",
            yt_page,
            "xmlhttprequest"
        ));
        assert!(!check_should_block(
            &engine,
            "https://rr1---sn-4g5e6nsz.googlevideo.com/videoplayback?expire=1700000000&mime=video/mp4",
            yt_page,
            "media"
        ));

        let css = build_cosmetic_css(&engine, yt_page);
        assert!(css.contains("ad-slot-renderer"));
    }
}
