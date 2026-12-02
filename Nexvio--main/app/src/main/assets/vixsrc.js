/*
 * Vixsrc provider for Nexvio.
 * Adapted from the GPL-3.0 yoruix/nuvio-providers project.
 * Upstream: https://github.com/yoruix/nuvio-providers
 */
"use strict";

var BASE_URL = "https://vixsrc.to";
var USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36";

function request(url, headers) {
  return fetch(url, {
    method: "GET",
    headers: Object.assign({
      "User-Agent": USER_AGENT,
      "Accept": "application/json, text/javascript, */*; q=0.01",
      "Accept-Language": "en-US,en;q=0.9",
      "Referer": BASE_URL + "/",
      "Origin": BASE_URL
    }, headers || {})
  }).then(function (response) {
    if (!response.ok) {
      // Keep provider failures diagnosable without exposing signed playlist tokens
      // or dumping an entire provider error page into the app's diagnostics.
      return response.text().catch(function () { return ""; }).then(function (body) {
        var text = String(body || "").toLowerCase();
        var contentType = response.headers.get("content-type") || "unknown";
        var server = response.headers.get("server") || "unknown";
        var cfMitigated = response.headers.get("cf-mitigated") || "";
        var reason = "provider-error";
        if (cfMitigated.toLowerCase() === "challenge" ||
            text.indexOf("just a moment") >= 0 ||
            text.indexOf("challenge-platform") >= 0 ||
            text.indexOf("verify you are human") >= 0) {
          reason = "anti-bot-challenge";
        } else if (text.indexOf("rate limit") >= 0 || text.indexOf("too many requests") >= 0) {
          reason = "rate-limited";
        } else if (text.indexOf("access denied") >= 0 || text.indexOf("forbidden") >= 0) {
          reason = "access-denied";
        } else if (contentType.toLowerCase().indexOf("text/html") >= 0) {
          reason = "html-error-page";
        }
        // Never expose short-lived signed playlist credentials in diagnostics.
        var safeUrl = String(url).replace(/([?&](?:token|expires)=)[^&]*/ig, "$1[redacted]");
        throw new Error("HTTP " + response.status + " from " + safeUrl +
          " [reason=" + reason + "; content-type=" + contentType +
          "; server=" + server + "]");
      });
    }
    return response;
  });
}

function normalizePlaylistUrl(value) {
  // Decode HTML-escaped query separators before making the signed request.
  var url = String(value || "").trim();
  url = url.replace(/&amp;/gi, "&").replace(/&#0*38;/gi, "&").replace(/&#x0*26;/gi, "&");
  url = url.replace(/&quot;/gi, '"').replace(/&#0*39;/gi, "'").replace(/&#x0*27;/gi, "'");
  var backslash = String.fromCharCode(92);
  url = url.split(backslash + "/").join("/");
  url = url.split(backslash).join("/");
  url = url.replace(/\s/g, "");
  if (url.indexOf("https:/") === 0 && url.indexOf("https://") !== 0) {
    var httpsHost = url.substring(7);
    while (httpsHost.charAt(0) === "/") httpsHost = httpsHost.substring(1);
    url = "https://" + httpsHost;
  } else if (url.indexOf("http:/") === 0 && url.indexOf("http://") !== 0) {
    var httpHost = url.substring(6);
    while (httpHost.charAt(0) === "/") httpHost = httpHost.substring(1);
    url = "http://" + httpHost;
  }
  return url;
}

function extractPlaylistData(html) {
  // Vixsrc now serves an API response containing an embed path, then the
  // embed page contains the signed playlist URL and short-lived token.
  var token = html.match(/["']?token["']?\s*:\s*["']([^"']+)["']/i);
  var expires = html.match(/["']?expires["']?\s*:\s*["']?(\d+)["']?/i);
  var playlist = html.match(/["']?url["']?\s*:\s*["']([^"']+)["']/i);
  if (!token || !expires || !playlist) return null;
  var expirySeconds = Number(expires[1]);
  if (isFinite(expirySeconds) && expirySeconds > 0 && expirySeconds * 1000 < Date.now()) {
    throw new Error("Vixsrc returned an expired stream token");
  }
  // Remove formatting whitespace from provider token/expiry serialization.
  return {
    token: String(token[1]).replace(/\s/g, ""),
    expires: String(expires[1]).replace(/\s/g, ""),
    playlist: normalizePlaylistUrl(playlist[1])
  };
}

function getStreams(tmdbId, mediaType, seasonNum, episodeNum, title, year) {
  mediaType = mediaType === "tv" ? "tv" : "movie";
  var pageUrl = mediaType === "tv"
    ? BASE_URL + "/tv/" + encodeURIComponent(tmdbId) + "/" + seasonNum + "/" + episodeNum
    : BASE_URL + "/movie/" + encodeURIComponent(tmdbId);
  var apiUrl = mediaType === "tv"
    ? BASE_URL + "/api/tv/" + encodeURIComponent(tmdbId) + "/" + seasonNum + "/" + episodeNum
    : BASE_URL + "/api/movie/" + encodeURIComponent(tmdbId);

  console.log("[Vixsrc] Trying canonical page -> masterPlaylist extraction first");
  var info = { title: title || "Vixsrc", year: year || "" };
  function fetchMasterFromPage(url, referer) {
      return request(url, {
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Referer": referer
      }).then(function (response) {
        return response.text();
      }).then(function (html) {
        var data = extractPlaylistData(html);
        if (data) return data;
        // Some Vixsrc pages expose the playlist as a direct HLS URL instead
        // of the token/url object.
        var direct = html.match(/https?:\/\/[^"'\s]+\.m3u8[^"'\s]*/i);
        if (direct) return { token: "", expires: "", playlist: normalizePlaylistUrl(direct[0]) };
        return null;
      });
    }

  return fetchMasterFromPage(pageUrl, BASE_URL + "/").then(function (data) {
      if (data) {
        console.log("[Vixsrc] Extracted stream data from canonical page");
        return { info: info, data: data };
      }
      console.log("[Vixsrc] Canonical page had no playlist; trying API embed fallback");
      return request(apiUrl, { "Referer": pageUrl }).then(function (response) {
        return response.json();
      }).then(function (apiData) {
        if (!apiData || !apiData.src) throw new Error("Vixsrc API response did not contain an embed path");
        var embedUrl = apiData.src.indexOf("http") === 0 ? apiData.src : BASE_URL + (apiData.src.charAt(0) === "/" ? "" : "/") + apiData.src;
        return fetchMasterFromPage(embedUrl, pageUrl).then(function (embedData) {
          if (!embedData) throw new Error("Vixsrc canonical and embed pages contained no playlist data");
          return { info: info, data: embedData };
        });
      });
    }).then(function (resolved) {
      var data = resolved.data;
      var masterUrl = data.playlist;
      if (data.token && data.expires) {
        // Add only missing parameters: provider URLs may already contain a
        // partial or complete signature (for example ?cf=1&token=...).
        var query = masterUrl.split("?")[1] || "";
        var hasParam = function (name) {
          return new RegExp("(?:^|&)" + name + "=", "i").test(query);
        };
        var additions = [];
        if (!hasParam("token")) additions.push("token=" + encodeURIComponent(data.token));
        if (!hasParam("expires")) additions.push("expires=" + encodeURIComponent(data.expires));
        if (!hasParam("h")) additions.push("h=1");
        if (!hasParam("lang")) additions.push("lang=en");
        if (additions.length) masterUrl += (masterUrl.indexOf("?") >= 0 ? "&" : "?") + additions.join("&");
      }
      console.log("[Vixsrc] Fetching HLS master playlist");
      // Vixsrc's signed playlist endpoint commonly expects requests to originate
      // from the provider site itself. Some TV pages also accept the exact episode
      // URL as Referer, so retry that context only when the root Referer is denied.
      function fetchMaster(referer) {
        return request(masterUrl, {
          "Accept": "application/vnd.apple.mpegurl, application/x-mpegURL, */*",
          "Referer": referer
        }).then(function (response) { return response.text(); });
      }
      return fetchMaster(BASE_URL + "/").catch(function (error) {
        if (!/HTTP 403/.test(error && error.message ? error.message : String(error))) throw error;
        console.log("[Vixsrc] Playlist denied with site Referer; retrying with media page Referer");
        return fetchMaster(pageUrl);
      }).then(function (playlistText) {
        if (!playlistText || playlistText.indexOf("#EXTM3U") < 0) {
          throw new Error("Vixsrc response was not a valid HLS playlist");
        }
        var subtitles = [];
        var subtitleRegex = /#EXT-X-MEDIA:[^\n]*TYPE=SUBTITLES[^\n]*URI="([^"]+)"[^\n]*/g;
        var match;
        while ((match = subtitleRegex.exec(playlistText)) !== null) {
          var label = (match[0].match(/NAME="([^"]+)"/) || [])[1] || "Subtitle";
          var subtitleUrl = match[1].indexOf("http") === 0 ? match[1] :
            (match[1].charAt(0) === "/" ? BASE_URL + match[1] : masterUrl.substring(0, masterUrl.lastIndexOf("/") + 1) + match[1]);
          subtitles.push({ url: subtitleUrl, language: label, name: label, headers: { "Referer": pageUrl, "User-Agent": USER_AGENT } });
        }

        // Create one selectable result per resolution, but keep every result pointed
        // at the SAME master playlist. Media3 applies the requested video track
        // override after reading the master, so separate audio renditions remain attached.
        var availableHeights = [];
        var lines = playlistText.split(/\r?\n/);
        for (var i = 0; i < lines.length; i++) {
          if (lines[i].indexOf("#EXT-X-STREAM-INF:") !== 0) continue;
          var resolution = lines[i].match(/RESOLUTION=\d+x(\d+)/i);
          if (!resolution) continue;
          var height = Number(resolution[1]);
          if ([2160, 1080, 720, 480, 360].indexOf(height) >= 0 && availableHeights.indexOf(height) < 0) {
            availableHeights.push(height);
          }
        }
        availableHeights.sort(function (a, b) { return b - a; });
        if (availableHeights.length === 0) availableHeights = [0];
        console.log("[Vixsrc] Master playlist quality options: " + availableHeights.join(", "));
        return availableHeights.map(function (height) {
          return {
            name: "Vixsrc",
            title: info.title + (info.year ? " (" + info.year + ")" : ""),
            url: masterUrl,
            quality: height > 0 ? height + "p" : "Auto",
            type: "direct",
            headers: { "Referer": pageUrl, "Origin": BASE_URL, "User-Agent": USER_AGENT },
            subtitles: subtitles
          };
        });
      });
  }).catch(function (error) {
    console.error("[Vixsrc] Extraction failed: " + (error && error.message ? error.message : String(error)));
    throw error;
  });
}

module.exports = { getStreams: getStreams };
