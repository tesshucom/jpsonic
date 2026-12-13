/*
 * This file is part of Jpsonic.
 *
 * Jpsonic is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Jpsonic is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 *
 * (C) 2022 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import java.time.Instant;

import com.tesshu.jpsonic.domain.provider.state.ScannerStateProvider;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.persistence.api.entity.Album;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.persistence.api.repository.AlbumDao;
import com.tesshu.jpsonic.persistence.api.repository.MediaFileDao;
import com.tesshu.jpsonic.service.MediaFileService;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.springframework.stereotype.Service;

@Service
public class WritableMediaFileService {

    private final ScannerStateProvider scannerState;
    private final MediaFileDao mediaFileDao;
    private final MediaFileService mediaFileService;
    private final AlbumDao albumDao;
    private final DatabaseTime databaseTime;

    public WritableMediaFileService(MediaFileDao mediaFileDao, ScannerStateProvider scannerState,
            MediaFileService mediaFileService, AlbumDao albumDao, DatabaseTime databaseTime) {
        super();
        this.mediaFileDao = mediaFileDao;
        this.scannerState = scannerState;
        this.mediaFileService = mediaFileService;
        this.albumDao = albumDao;
        this.databaseTime = databaseTime;
    }

    // TODO: Move this method to the Playback feature.
    // Play count updates are governed by Playback event transitions
    // and monitoring, rather than being a Domain operation.
    public void incrementPlayCount(@NonNull MediaFile file) {
        Instant now = databaseTime.now();
        mediaFileDao.updatePlayCount(file.getPathString(), now, file.getPlayCount() + 1);
        MediaFile parent = mediaFileService.getParentOf(file);
        if (parent != null && !mediaFileService.isRoot(parent)) {
            mediaFileDao.updatePlayCount(parent.getPathString(), now, parent.getPlayCount() + 1);
        }
        Album album = albumDao.getAlbum(file.getAlbumArtist(), file.getAlbumName());
        if (album != null) {
            albumDao
                .updatePlayCount(album.getArtist(), album.getName(), now, album.getPlayCount() + 1);
        }
    }

    // TODO: Remove this method when tag editing is removed.
    public void resetLastScanned(@NonNull MediaFile album) {
        if (scannerState.isScanning()) {
            return;
        }
        mediaFileDao.resetLastScanned(album.getId());
        for (MediaFile child : mediaFileDao.getChildrenOf(album.getPathString())) {
            mediaFileDao.resetLastScanned(child.getId());
        }
    }
}
