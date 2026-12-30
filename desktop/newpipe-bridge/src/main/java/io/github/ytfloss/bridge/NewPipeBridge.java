package io.github.ytfloss.bridge;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.grack.nanojson.JsonWriter;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.channel.ChannelInfo;
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo;
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs;
import org.schabi.newpipe.extractor.comments.CommentsInfo;
import org.schabi.newpipe.extractor.comments.CommentsInfoItem;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.kiosk.KioskExtractor;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamSegment;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight headless JVM bridge exposing NewPipeExtractor v0.26.5 to YT Floss Desktop
 * over newline-delimited JSON stdin/stdout.
 */
public final class NewPipeBridge {
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0";
    private static final String NEWPIPE_VERSION = "v0.26.5";
    private static final Pattern VIDEO_ID_PATTERN =
            Pattern.compile("(?:v=|youtu\\.be/|shorts/|embed/|live/)([a-zA-Z0-9_-]{11})");

    private static final ThreadLocal<String> REQUEST_COOKIE_HEADER = new ThreadLocal<>();
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build();

    private static final Downloader DOWNLOADER = new Downloader() {
        @Override
        public Response execute(Request request) throws IOException, ReCaptchaException {
            String method = request.httpMethod();
            byte[] dataToSend = request.dataToSend();
            RequestBody body = null;
            if (dataToSend != null) {
                body = RequestBody.create(dataToSend, (MediaType) null);
            } else if ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)) {
                body = RequestBody.create(new byte[0], (MediaType) null);
            }

            okhttp3.Request.Builder builder = new okhttp3.Request.Builder()
                    .url(request.url())
                    .method(method, body)
                    .addHeader("User-Agent", USER_AGENT);

            Map<String, List<String>> headers = request.headers();
            boolean hasCookie = false;
            if (headers != null) {
                for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                    String name = entry.getKey();
                    if ("Cookie".equalsIgnoreCase(name) && entry.getValue() != null && !entry.getValue().isEmpty()) {
                        hasCookie = true;
                    }
                    builder.removeHeader(name);
                    if (entry.getValue() != null) {
                        for (String value : entry.getValue()) {
                            builder.addHeader(name, value);
                        }
                    }
                }
            }

            if (!hasCookie) {
                String cookie = REQUEST_COOKIE_HEADER.get();
                if (cookie != null && !cookie.isBlank()) {
                    builder.addHeader("Cookie", cookie);
                }
            }

            try (okhttp3.Response res = HTTP_CLIENT.newCall(builder.build()).execute()) {
                if (res.code() == 429) {
                    throw new ReCaptchaException("reCaptcha Challenge requested", request.url());
                }
                String resBody = res.body() != null ? res.body().string() : "";
                return new Response(
                        res.code(),
                        res.message(),
                        res.headers().toMultimap(),
                        resBody,
                        res.request().url().toString()
                );
            }
        }
    };

    private static volatile String activeRegion = "US";

    private static synchronized void ensureInit(String region) {
        String normalized = (region == null || region.isBlank()) ? "US" : region.trim().toUpperCase(Locale.ROOT);
        if (!normalized.equals(activeRegion) || NewPipe.getDownloader() == null) {
            NewPipe.init(DOWNLOADER, Localization.fromLocale(Locale.ENGLISH), new ContentCountry(normalized));
            activeRegion = normalized;
        }
    }

    public static void main(String[] args) throws Exception {
        ensureInit("US");
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String id = "";
            try {
                JsonObject req = JsonParser.object().from(trimmed);
                id = req.getString("id", "");
                String cmd = req.getString("cmd", "");
                String region = req.getString("region", activeRegion);
                String cookieHeader = req.getString("cookieHeader", "");
                ensureInit(region);
                REQUEST_COOKIE_HEADER.set(cookieHeader != null && !cookieHeader.isBlank() ? cookieHeader : null);
                try {
                    Object data = dispatch(cmd, req);
                    JsonObject resp = new JsonObject();
                    resp.put("id", id);
                    resp.put("ok", true);
                    resp.put("data", data);
                    out.println(JsonWriter.string(resp));
                } finally {
                    REQUEST_COOKIE_HEADER.remove();
                }
            } catch (Throwable err) {
                String msg = err.getMessage();
                if (msg == null || msg.isBlank()) {
                    msg = err.getClass().getSimpleName();
                }
                JsonObject resp = new JsonObject();
                resp.put("id", id);
                resp.put("ok", false);
                resp.put("error", msg);
                out.println(JsonWriter.string(resp));
            }
        }
    }

    private static Object dispatch(String cmd, JsonObject req) throws Exception {
        return switch (cmd) {
            case "ping" -> JsonObject.builder()
                    .value("version", NEWPIPE_VERSION)
                    .value("region", activeRegion)
                    .done();
            case "suggest" -> handleSuggest(req.getString("query", ""));
            case "search" -> handleSearch(req.getString("query", ""), req.getInt("limit", 24));
            case "feed" -> handleFeed(req.getString("category", "for_you"));
            case "channel" -> handleChannel(req.getString("channelUrl", ""), req.getInt("limit", 24));
            case "stream" -> handleStream(req.getString("url", ""));
            case "comments" -> handleComments(req.getString("url", ""), req.getInt("limit", 30));
            default -> throw new IllegalArgumentException("Unknown command: " + cmd);
        };
    }

    private static JsonArray handleSuggest(String query) throws Exception {
        JsonArray arr = new JsonArray();
        if (query == null || query.isBlank()) return arr;
        List<String> list = ServiceList.YouTube.getSuggestionExtractor().suggestionList(query.trim());
        int count = Math.min(8, list.size());
        for (int i = 0; i < count; i++) {
            arr.add(list.get(i));
        }
        return arr;
    }

    private static JsonArray handleSearch(String query, int limit) throws Exception {
        JsonArray arr = new JsonArray();
        if (query == null || query.isBlank()) return arr;
        StreamingService yt = ServiceList.YouTube;
        SearchQueryHandler handler;
        try {
            handler = yt.getSearchQHFactory().fromQuery(query.trim(), List.of("videos"), "");
        } catch (Exception ignored) {
            handler = yt.getSearchQHFactory().fromQuery(query.trim());
        }
        SearchInfo info = SearchInfo.getInfo(yt, handler);
        int cap = Math.max(1, Math.min(40, limit));
        for (InfoItem item : info.getRelatedItems()) {
            if (item instanceof StreamInfoItem si) {
                arr.add(toVideoJson(si));
                if (arr.size() >= cap) break;
            }
        }
        return arr;
    }

    private static JsonArray handleFeed(String category) throws Exception {
        String cat = category == null ? "for_you" : category.trim().toLowerCase(Locale.ROOT);
        if ("for_you".equals(cat) || "trending".equals(cat)) {
            try {
                KioskExtractor<?> extractor = ServiceList.YouTube.getKioskList().getDefaultKioskExtractor();
                extractor.fetchPage();
                JsonArray arr = new JsonArray();
                for (InfoItem item : extractor.getInitialPage().getItems()) {
                    if (item instanceof StreamInfoItem si) {
                        arr.add(toVideoJson(si));
                        if (arr.size() >= 30) break;
                    }
                }
                if (!arr.isEmpty()) return arr;
            } catch (Exception ignored) {
                // fall back to search query
            }
        }
        String query = switch (cat) {
            case "music" -> "official music video 2026";
            case "gaming" -> "gaming highlights walkthrough";
            case "tech" -> "tech review programming hardware";
            case "live" -> "live stream news music";
            case "podcasts" -> "podcast full episode interview";
            default -> "trending popular videos";
        };
        return handleSearch(query, 24);
    }

    private static JsonArray handleChannel(String channelUrl, int limit) throws Exception {
        JsonArray arr = new JsonArray();
        if (channelUrl == null || channelUrl.isBlank()) return arr;
        StreamingService yt = ServiceList.YouTube;
        ChannelInfo info = ChannelInfo.getInfo(yt, channelUrl.trim());
        ListLinkHandler chosenTab = null;
        for (ListLinkHandler tab : info.getTabs()) {
            for (String f : tab.getContentFilters()) {
                if (ChannelTabs.VIDEOS.equalsIgnoreCase(f)) {
                    chosenTab = tab;
                    break;
                }
            }
            if (chosenTab != null) break;
        }
        if (chosenTab == null && !info.getTabs().isEmpty()) {
            chosenTab = info.getTabs().get(0);
        }
        if (chosenTab == null) return arr;
        ChannelTabInfo tabInfo = ChannelTabInfo.getInfo(yt, chosenTab);
        int cap = Math.max(1, Math.min(40, limit));
        for (InfoItem item : tabInfo.getRelatedItems()) {
            if (item instanceof StreamInfoItem si) {
                arr.add(toVideoJson(si));
                if (arr.size() >= cap) break;
            }
        }
        return arr;
    }

    private static JsonObject handleStream(String urlOrId) throws Exception {
        String raw = urlOrId == null ? "" : urlOrId.trim();
        String url = raw.matches("^[a-zA-Z0-9_-]{11}$")
                ? "https://www.youtube.com/watch?v=" + raw
                : raw;
        if (url.isBlank()) throw new IllegalArgumentException("Empty video URL");

        StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, url);
        boolean isLive = isLiveType(info.getStreamType());
        String videoId = extractVideoId(info.getUrl());
        if (videoId.isBlank()) videoId = nonNull(info.getId());

        List<VideoStream> muxed = new ArrayList<>();
        for (VideoStream vs : info.getVideoStreams()) {
            if (vs.isUrl() && vs.getContent() != null && !vs.getContent().isBlank()) muxed.add(vs);
        }
        muxed.sort(Comparator.comparingInt(NewPipeBridge::heightOf).reversed());

        List<VideoStream> videoOnly = new ArrayList<>();
        for (VideoStream vs : info.getVideoOnlyStreams()) {
            if (vs.isUrl() && vs.getContent() != null && !vs.getContent().isBlank()) videoOnly.add(vs);
        }
        videoOnly.sort(Comparator.comparingInt(NewPipeBridge::heightOf).reversed());

        List<AudioStream> audio = new ArrayList<>();
        for (AudioStream as : info.getAudioStreams()) {
            if (as.isUrl() && as.getContent() != null && !as.getContent().isBlank()) audio.add(as);
        }
        audio.sort((a, b) -> Integer.compare(
                Math.max(b.getAverageBitrate(), b.getBitrate() / 1000),
                Math.max(a.getAverageBitrate(), a.getBitrate() / 1000)
        ));

        Map<String, JsonObject> qualityMap = new LinkedHashMap<>();
        for (VideoStream vs : muxed) {
            int h = heightOf(vs);
            if (h < 144) continue;
            String key = h + "p";
            if (!qualityMap.containsKey(key)) {
                qualityMap.put(key, videoStreamToJson(vs, h, true));
            }
        }
        for (VideoStream vs : videoOnly) {
            int h = heightOf(vs);
            if (h < 144) continue;
            String key = h + "p";
            if (!qualityMap.containsKey(key)) {
                qualityMap.put(key, videoStreamToJson(vs, h, false));
            }
        }
        List<Map.Entry<String, JsonObject>> sortedQuals = new ArrayList<>(qualityMap.entrySet());
        sortedQuals.sort((a, b) -> Integer.compare(b.getValue().getInt("height"), a.getValue().getInt("height")));
        JsonArray qualitiesArr = new JsonArray();
        for (Map.Entry<String, JsonObject> e : sortedQuals) qualitiesArr.add(e.getValue());

        String hlsUrl = nonNull(info.getHlsUrl());
        String directVideoUrl = "";
        boolean isHlsFallback = false;
        for (VideoStream vs : muxed) {
            String ext = vs.getFormat() != null ? vs.getFormat().getSuffix() : "";
            if ("mp4".equalsIgnoreCase(ext)) {
                directVideoUrl = vs.getContent();
                break;
            }
        }
        if (directVideoUrl.isBlank() && !muxed.isEmpty()) {
            directVideoUrl = muxed.get(0).getContent();
        }
        if (directVideoUrl.isBlank() && !hlsUrl.isBlank()) {
            directVideoUrl = hlsUrl;
            isHlsFallback = true;
        }

        String directAudioUrl = "";
        JsonArray audioArr = new JsonArray();
        for (AudioStream as : audio) {
            String ext = as.getFormat() != null ? as.getFormat().getSuffix().toLowerCase(Locale.ROOT) : "m4a";
            if (directAudioUrl.isBlank() && "m4a".equals(ext)) {
                directAudioUrl = as.getContent();
            }
            if (audioArr.size() < 4) {
                int abr = Math.max(as.getAverageBitrate(), as.getBitrate() / 1000);
                audioArr.add(JsonObject.builder()
                        .value("formatId", nonNull(as.getItagItem() != null ? String.valueOf(as.getItagItem().id) : ""))
                        .value("ext", ext)
                        .value("abr", abr)
                        .value("url", as.getContent())
                        .value("filesize", 0)
                        .done());
            }
        }
        if (directAudioUrl.isBlank() && !audio.isEmpty()) {
            directAudioUrl = audio.get(0).getContent();
        }

        JsonArray chaptersArr = new JsonArray();
        for (StreamSegment seg : info.getStreamSegments()) {
            chaptersArr.add(JsonObject.builder()
                    .value("title", nonNull(seg.getTitle()))
                    .value("start", seg.getStartTimeSeconds())
                    .value("end", 0)
                    .done());
        }

        JsonArray relatedArr = new JsonArray();
        for (InfoItem item : info.getRelatedItems()) {
            if (item instanceof StreamInfoItem si) {
                relatedArr.add(toVideoJson(si));
                if (relatedArr.size() >= 18) break;
            }
        }

        String desc = info.getDescription() != null ? nonNull(info.getDescription().getContent()) : "";
        String thumb = largestImageUrl(info.getThumbnails());
        if (thumb.isBlank() && videoId.length() == 11) {
            thumb = "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
        }

        return JsonObject.builder()
                .value("id", videoId)
                .value("url", nonNull(info.getUrl()))
                .value("title", nonNull(info.getName()))
                .value("description", desc)
                .value("channelName", nonNull(info.getUploaderName()))
                .value("channelUrl", nonNull(info.getUploaderUrl()))
                .value("subscriberCount", info.getUploaderSubscriberCount())
                .value("thumbnailUrl", thumb)
                .value("durationSeconds", isLive && info.getDuration() < 0 ? 0L : info.getDuration())
                .value("viewCount", info.getViewCount())
                .value("likeCount", info.getLikeCount())
                .value("uploadDate", nonNull(info.getTextualUploadDate()))
                .value("isLive", isLive)
                .value("directVideoUrl", directVideoUrl.isBlank() ? null : directVideoUrl)
                .value("directAudioUrl", directAudioUrl.isBlank() ? null : directAudioUrl)
                .value("isHlsFallback", isHlsFallback)
                .value("qualities", qualitiesArr)
                .value("audioStreams", audioArr)
                .value("chapters", chaptersArr)
                .value("relatedVideos", relatedArr)
                .value("resolvedBy", "newpipe")
                .done();
    }

    private static JsonArray handleComments(String videoUrl, int limit) throws Exception {
        JsonArray arr = new JsonArray();
        if (videoUrl == null || videoUrl.isBlank()) return arr;
        CommentsInfo info = CommentsInfo.getInfo(ServiceList.YouTube, videoUrl.trim());
        int cap = Math.max(1, Math.min(50, limit));
        for (InfoItem item : info.getRelatedItems()) {
            if (item instanceof CommentsInfoItem c) {
                arr.add(JsonObject.builder()
                        .value("author", nonNull(c.getUploaderName()))
                        .value("authorAvatarUrl", largestImageUrl(c.getUploaderAvatars()))
                        .value("text", c.getCommentText() != null ? nonNull(c.getCommentText().getContent()) : "")
                        .value("publishedText", nonNull(c.getTextualUploadDate()))
                        .value("likeCount", c.getLikeCount())
                        .value("isPinned", c.isPinned())
                        .value("isHearted", c.isHeartedByUploader())
                        .done());
                if (arr.size() >= cap) break;
            }
        }
        return arr;
    }

    private static JsonObject videoStreamToJson(VideoStream vs, int height, boolean isMuxed) {
        String ext = vs.getFormat() != null ? vs.getFormat().getSuffix().toLowerCase(Locale.ROOT) : "mp4";
        boolean isHls = vs.getDeliveryMethod() == DeliveryMethod.HLS;
        return JsonObject.builder()
                .value("label", height + "p")
                .value("height", height)
                .value("ext", ext)
                .value("url", vs.getContent())
                .value("isMuxed", isMuxed)
                .value("isHls", isHls)
                .value("formatId", nonNull(vs.getItagItem() != null ? String.valueOf(vs.getItagItem().id) : ""))
                .value("filesize", 0)
                .done();
    }

    private static JsonObject toVideoJson(StreamInfoItem si) {
        String url = nonNull(si.getUrl());
        String id = extractVideoId(url);
        if (id.isBlank()) id = String.valueOf(url.hashCode());
        String thumb = largestImageUrl(si.getThumbnails());
        if (thumb.isBlank() && id.length() == 11) {
            thumb = "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg";
        }
        long dur = si.getDuration();
        boolean isLive = isLiveType(si.getStreamType());
        boolean isShort = si.isShortFormContent() || (dur > 0 && dur <= 61 && !isLive);
        return JsonObject.builder()
                .value("id", id)
                .value("url", url)
                .value("title", nonNull(si.getName()))
                .value("channelName", nonNull(si.getUploaderName()))
                .value("channelUrl", nonNull(si.getUploaderUrl()))
                .value("thumbnailUrl", thumb)
                .value("durationSeconds", dur < 0 ? 0L : dur)
                .value("viewCount", si.getViewCount())
                .value("uploadDate", nonNull(si.getTextualUploadDate()))
                .value("isLive", isLive)
                .value("isShort", isShort)
                .done();
    }

    private static int heightOf(VideoStream vs) {
        if (vs.getHeight() > 0) return vs.getHeight();
        String res = vs.getResolution();
        if (res != null) {
            String digits = res.replaceAll("[^0-9]", "");
            if (!digits.isEmpty()) {
                try {
                    return Integer.parseInt(digits);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return 0;
    }

    private static String largestImageUrl(List<Image> images) {
        if (images == null || images.isEmpty()) return "";
        Image best = Collections.max(images, Comparator.comparingInt(Image::getWidth));
        return best != null ? nonNull(best.getUrl()) : "";
    }

    private static boolean isLiveType(StreamType type) {
        return type == StreamType.LIVE_STREAM
                || type == StreamType.AUDIO_LIVE_STREAM
                || type == StreamType.POST_LIVE_STREAM
                || type == StreamType.POST_LIVE_AUDIO_STREAM;
    }

    private static String extractVideoId(String url) {
        if (url == null || url.isBlank()) return "";
        Matcher m = VIDEO_ID_PATTERN.matcher(url);
        return m.find() ? m.group(1) : "";
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }
}
