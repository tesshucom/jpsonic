package com.tesshu.jpsonic.infrastructure.search;

import java.util.List;

import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.persistence.api.entity.Album;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.persistence.param.ShuffleSelectionParam;

public interface LegacyIndexedRandomizer {

    // From Subsonic Controller
    List<MediaFile> getRandomSongs(ShuffleSelectionParam criteria);

    // From Subsonic Controller
    List<Album> getRandomAlbumsId3(int count, List<MusicFolder> musicFolders);

    // From Subsonic Controller
    List<MediaFile> getSongsByGenres(String genres, long offset, long count,
            List<MusicFolder> musicFolders, MediaFile.MediaType... types);

    // From Subsonic Controller
    List<Album> getAlbumId3sByGenres(String genres, long offset, long count,
            List<MusicFolder> musicFolders);

    // From Subsonic Controller, ajax
    List<MediaFile> getRandomAlbums(int count, List<MusicFolder> musicFolders);

    // From Subsonic Controller, web
    List<MediaFile> getAlbumsByGenres(String genres, long offset, long count,
            List<MusicFolder> musicFolders);
}
