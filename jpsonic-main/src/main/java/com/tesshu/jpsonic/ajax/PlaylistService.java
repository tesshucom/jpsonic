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
 * (C) 2009 Sindre Mehus
 * (C) 2016 Airsonic Authors
 * (C) 2018 tesshucom
 */

package com.tesshu.jpsonic.ajax;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.domain.provider.resource.MusicFolderProvider;
import com.tesshu.jpsonic.feature.i18n.AirsonicLocaleResolver;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.infrastructure.filesystem.LibraryAccessPolicy;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.persistence.api.entity.Player;
import com.tesshu.jpsonic.persistence.api.entity.Playlist;
import com.tesshu.jpsonic.persistence.api.repository.MediaFileDao;
import com.tesshu.jpsonic.service.MediaFileService;
import com.tesshu.jpsonic.service.PlayerService;
import com.tesshu.jpsonic.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.ServletRequestBindingException;

/**
 * Provides AJAX-enabled services for manipulating playlists. This class is used
 * by the DWR framework (http://getahead.ltd.uk/dwr/).
 *
 * @author Sindre Mehus
 */
@Service("ajaxPlaylistService")
public class PlaylistService {

    private final MusicFolderProvider musicFolderProvider;
    private final LibraryAccessPolicy libraryAccessPolicy;
    private final UserService userService;
    private final MediaFileService mediaFileService;
    private final com.tesshu.jpsonic.service.PlaylistService deligate;
    private final MediaFileDao mediaFileDao;
    private final PlayerService playerService;
    private final AirsonicLocaleResolver airsonicLocaleResolver;
    private final AjaxHelper ajaxHelper;
    private final DatabaseTime databaseTime;

    public PlaylistService(MusicFolderProvider musicFolderProvider,
            LibraryAccessPolicy libraryAccessPolicy, UserService userService,
            MediaFileService mediaFileService,
            @Qualifier("playlistService") com.tesshu.jpsonic.service.PlaylistService deligate,
            MediaFileDao mediaFileDao, PlayerService playerService,
            AirsonicLocaleResolver airsonicLocaleResolver, AjaxHelper ajaxHelper,
            DatabaseTime databaseTime) {
        super();
        this.musicFolderProvider = musicFolderProvider;
        this.libraryAccessPolicy = libraryAccessPolicy;
        this.userService = userService;
        this.mediaFileService = mediaFileService;
        this.deligate = deligate;
        this.mediaFileDao = mediaFileDao;
        this.playerService = playerService;
        this.airsonicLocaleResolver = airsonicLocaleResolver;
        this.ajaxHelper = ajaxHelper;
        this.databaseTime = databaseTime;
    }

    public List<Playlist> getReadablePlaylists() {
        HttpServletRequest request = ajaxHelper.getHttpServletRequest();
        String username = userService.getCurrentUsername(request);
        return deligate.getReadablePlaylistsForUser(username);
    }

    public List<Playlist> getWritablePlaylists() {
        HttpServletRequest request = ajaxHelper.getHttpServletRequest();
        String username = userService.getCurrentUsername(request);
        return deligate.getWritablePlaylistsForUser(username);
    }

    public PlaylistInfo getPlaylist(int id) {
        HttpServletRequest request = ajaxHelper.getHttpServletRequest();

        Playlist playlist = deligate.getPlaylist(id);

        /*
         * If you want to use java.time with DWR, you can do it by registering custom
         * outbound converter. (However, there is no such necessity now. If the fields
         * not used in the code below are intentionally nulled)
         */
        if (playlist != null) {
            playlist.setCreated(null);
            playlist.setChanged(null);
        }

        List<MediaFile> files = deligate.getFilesInPlaylist(id, true);

        String username = userService.getCurrentUsername(request);
        mediaFileService.populateStarredDate(files, username);
        populateAccess(files, username);
        return new PlaylistInfo(playlist, createEntries(files));
    }

    private void populateAccess(List<MediaFile> files, String username) {
        for (MediaFile file : files) {
            if (!libraryAccessPolicy.isFolderAccessAllowed(file, username)) {
                file.setPresent(false);
            }
        }
    }

    public List<Playlist> createEmptyPlaylist() {
        HttpServletRequest request = ajaxHelper.getHttpServletRequest();
        DateTimeFormatter formatter = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

        Instant now = databaseTime.now();
        Playlist playlist = new Playlist();
        playlist.setUsername(userService.getCurrentUsername(request));
        playlist.setCreated(now);
        playlist.setChanged(now);
        playlist.setShared(false);
        playlist.setName(formatter.format(now));

        deligate.createPlaylist(playlist);
        return getReadablePlaylists();
    }

    public int createPlaylistForPlayQueue() throws ServletRequestBindingException {
        HttpServletRequest request = ajaxHelper.getHttpServletRequest();
        DateTimeFormatter formatter = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

        Instant now = databaseTime.now();
        Playlist playlist = new Playlist();
        playlist.setUsername(userService.getCurrentUsername(request));
        playlist.setCreated(now);
        playlist.setChanged(now);
        playlist.setShared(false);
        playlist.setName(formatter.format(now));
        deligate.createPlaylist(playlist);

        HttpServletResponse response = ajaxHelper.getHttpServletResponse();
        Player player = playerService.getPlayer(request, response);
        deligate.setFilesInPlaylist(playlist.getId(), player.getPlayQueue().getFiles());

        return playlist.getId();
    }

    public int createPlaylistForStarredSongs() {
        HttpServletRequest request = ajaxHelper.getHttpServletRequest();
        Locale locale = airsonicLocaleResolver.resolveLocale(request);

        Instant now = databaseTime.now();
        Playlist playlist = new Playlist();
        String username = userService.getCurrentUsernameStrict(request);
        playlist.setUsername(username);
        playlist.setCreated(now);
        playlist.setChanged(now);
        playlist.setShared(false);

        ResourceBundle bundle = ResourceBundle
            .getBundle("com.tesshu.jpsonic.feature.i18n.ResourceBundle", locale);
        DateTimeFormatter formatter = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());
        playlist.setName(bundle.getString("top.starred") + " " + formatter.format(now));

        deligate.createPlaylist(playlist);
        List<MusicFolder> musicFolders = musicFolderProvider.findMusicFoldersForUser(username);
        List<MediaFile> songs = mediaFileDao
            .getStarredFiles(0, Integer.MAX_VALUE, username, musicFolders);
        deligate.setFilesInPlaylist(playlist.getId(), songs);

        return playlist.getId();
    }

    public void appendToPlaylist(int playlistId, List<Integer> mediaFileIds) {
        List<MediaFile> files = deligate.getFilesInPlaylist(playlistId, true);
        for (Integer mediaFileId : mediaFileIds) {
            MediaFile file = mediaFileService.getMediaFile(mediaFileId);
            if (file != null) {
                files.add(file);
            }
        }
        deligate.setFilesInPlaylist(playlistId, files);
    }

    private List<PlaylistInfo.Entry> createEntries(List<MediaFile> files) {
        List<PlaylistInfo.Entry> result = new ArrayList<>();
        for (MediaFile file : files) {
            result
                .add(new PlaylistInfo.Entry(file.getId(), file.getTitle(), file.getArtist(),
                        file.getComposer(), file.getAlbumName(), file.getGenre(),
                        file.getDurationString(), file.getStarredDate() != null, file.isPresent()));
        }

        return result;
    }

    public PlaylistInfo toggleStar(int id, int index) {
        HttpServletRequest request = ajaxHelper.getHttpServletRequest();
        String username = userService.getCurrentUsername(request);
        List<MediaFile> files = deligate.getFilesInPlaylist(id, true);
        MediaFile file = files.get(index);

        boolean starred = mediaFileDao.getMediaFileStarredDate(file.getId(), username) != null;
        if (starred) {
            mediaFileDao.unstarMediaFile(file.getId(), username);
        } else {
            mediaFileDao.starMediaFile(file.getId(), username);
        }
        return getPlaylist(id);
    }

    public PlaylistInfo remove(int id, int index) {
        List<MediaFile> files = deligate.getFilesInPlaylist(id, true);
        files.remove(index);
        deligate.setFilesInPlaylist(id, files);
        return getPlaylist(id);
    }

    public PlaylistInfo up(int id, int index) {
        List<MediaFile> files = deligate.getFilesInPlaylist(id, true);
        if (index > 0) {
            MediaFile file = files.remove(index);
            files.add(index - 1, file);
            deligate.setFilesInPlaylist(id, files);
        }
        return getPlaylist(id);
    }

    @SuppressWarnings("PMD.UseVarargs") // Don't use varargs in Ajax
    public PlaylistInfo rearrange(int id, int[] indexes) {
        List<MediaFile> files = deligate.getFilesInPlaylist(id, true);
        MediaFile[] newFiles = new MediaFile[files.size()];
        for (int i = 0; i < indexes.length; i++) {
            newFiles[i] = files.get(indexes[i]);
        }
        deligate.setFilesInPlaylist(id, Arrays.asList(newFiles));
        return getPlaylist(id);
    }

    public PlaylistInfo down(int id, int index) {
        List<MediaFile> files = deligate.getFilesInPlaylist(id, true);
        if (index < files.size() - 1) {
            MediaFile file = files.remove(index);
            files.add(index + 1, file);
            deligate.setFilesInPlaylist(id, files);
        }
        return getPlaylist(id);
    }

    public void deletePlaylist(int id) {
        deligate.deletePlaylist(id);
    }

    public PlaylistInfo updatePlaylist(int id, String name, String comment, boolean shared) {
        Playlist playlist = deligate.getPlaylist(id);
        if (playlist == null) {
            throw new IllegalArgumentException("The specified playlist cannot be found.");
        }
        playlist.setName(name);
        playlist.setComment(comment);
        playlist.setShared(shared);
        deligate.updatePlaylist(playlist);
        return getPlaylist(id);
    }
}
