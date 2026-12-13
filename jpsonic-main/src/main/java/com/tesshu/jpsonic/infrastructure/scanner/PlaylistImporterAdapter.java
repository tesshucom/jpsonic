package com.tesshu.jpsonic.infrastructure.scanner;

import com.tesshu.jpsonic.service.PlaylistService;
import org.springframework.stereotype.Component;

@Component("playlistImporter")
public class PlaylistImporterAdapter implements PlaylistImporter {

    private final PlaylistService deligate;

    public PlaylistImporterAdapter(PlaylistService playlistService) {
        super();
        this.deligate = playlistService;
    }

    @Override
    public void importPlaylists() {
        deligate.importPlaylists();
    }
}
