package com.tac5studios.elementsteams.discord;

import com.google.gson.JsonObject;
import com.tac5studios.elementsteams.ElementsTeams;
import com.tac5studios.elementsteams.config.Features;
import com.tac5studios.elementsteams.config.Settings;
import com.tac5studios.elementsteams.messages.Msg;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Pattern;

/**
 * Discord webhook: team events posted to a channel (settings.toml [discord]).
 * Each event's text is messages.toml [discord] <event>; an empty line or an event left out of
 * [discord] events posts nothing. Sent off the server thread, so a slow Discord never holds the server up.
 * Only Discord's webhook address can be reached: the base is fixed here, settings.toml holds just the ID and token.
 */
public final class Webhook {

    private static final String BASE = "https://discord.com/api/webhooks/";
    private static final Pattern ID = Pattern.compile("\\d{15,25}");
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{20,100}");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private Webhook() {}

    public static boolean on() {
        return Features.on(Features.TEAMS, Features.WEBHOOK) && !Settings.webhookId().isEmpty() && !Settings.webhookToken().isEmpty();
    }

    /**
     * Post one event, e.g. post("created", "team", t.name, "player", name).
     * Events: created, disbanded, auto_disbanded, joined, left, allied, unallied, level_up.
     */
    public static void post(String event, Object... pairs) {
        if (!on() || !Settings.webhookEvents().contains(event)) return;
        String key = "discord." + event;
        if (!Msg.on(key)) return;
        String text = Msg.raw(key, pairs).replaceAll("&(#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR])", "");
        if (text.isBlank()) return;
        String id = Settings.webhookId(), token = Settings.webhookToken();
        if (!ID.matcher(id).matches() || !TOKEN.matcher(token).matches()) {
            ElementsTeams.LOGGER.warn("[Teams] The Discord webhook ID or token in settings.toml isn't valid.");
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("content", text);
        if (!Settings.webhookName().isBlank()) body.addProperty("username", Settings.webhookName());
        JsonObject mentions = new JsonObject();
        mentions.add("parse", new com.google.gson.JsonArray()); // never pings anyone
        body.add("allowed_mentions", mentions);
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + id + "/" + token))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();
            HTTP.sendAsync(req, HttpResponse.BodyHandlers.discarding()).whenComplete((res, ex) -> {
                if (ex != null) ElementsTeams.LOGGER.warn("[Teams] Discord webhook failed: {}", ex.toString());
                else if (res.statusCode() >= 300) ElementsTeams.LOGGER.warn("[Teams] Discord webhook answered {}", res.statusCode());
            });
        } catch (IllegalArgumentException ex) {
            ElementsTeams.LOGGER.warn("[Teams] The Discord webhook ID or token in settings.toml isn't valid.");
        }
    }
}
