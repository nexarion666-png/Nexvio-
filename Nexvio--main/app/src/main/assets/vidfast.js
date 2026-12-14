"use strict";

function getStreams(tmdbId, mediaType, seasonNum, episodeNum, title, year) {
  var id = encodeURIComponent(String(tmdbId || "").trim());
  if (!id) return Promise.resolve([]);
  var url = mediaType === "tv"
    ? "https://player.vidfast.vc/tv/" + id + "/" + Number(seasonNum) + "/" + Number(episodeNum)
    : "https://player.vidfast.vc/movie/" + id;
  return Promise.resolve([{
    name: "VidFast",
    title: title || "VidFast",
    url: url,
    quality: "In-app player",
    type: "embed",
    headers: {}
  }]);
}

module.exports = { getStreams: getStreams };
