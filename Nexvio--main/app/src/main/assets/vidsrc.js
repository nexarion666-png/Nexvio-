"use strict";

function getStreams(tmdbId, mediaType, seasonNum, episodeNum, title, year) {
  var id = encodeURIComponent(String(tmdbId || "").trim());
  if (!id) return Promise.resolve([]);
  var url = mediaType === "tv"
    ? "https://vidsrc.to/embed/tv/" + id + "/" + Number(seasonNum) + "/" + Number(episodeNum)
    : "https://vidsrc.to/embed/movie/" + id;
  return Promise.resolve([{
    name: "VidSrc",
    title: title || "VidSrc",
    url: url,
    quality: "In-app player",
    type: "embed",
    headers: {}
  }]);
}

module.exports = { getStreams: getStreams };
