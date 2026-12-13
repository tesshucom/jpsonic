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

package com.tesshu.jpsonic.persistence.api.repository;

import static com.tesshu.jpsonic.persistence.base.DaoUtils.prefix;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.infrastructure.collection.util.LegacyMap;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.persistence.api.entity.Album;
import com.tesshu.jpsonic.persistence.base.DaoUtils;
import com.tesshu.jpsonic.persistence.base.TemplateWrapper;
import com.tesshu.jpsonic.persistence.dialect.DialectAlbumDao;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Provides database services for albums.
 *
 * @author Sindre Mehus
 */
@SuppressWarnings({ "checkstyle:OverloadMethodsDeclarationOrder", "PMD.AvoidDuplicateLiterals",
        "PMD.FieldDeclarationsShouldBeAtStartOfClass" })
@Repository
public class AlbumDao {

    private static final String QUERY_COLUMNS = DaoUtils.getQueryColumns(Album.class);

    private final RowMapper<Album> rowMapper = DaoUtils.createRowMapper(Album.class);
    private final TemplateWrapper template;

    private final DialectAlbumDao dialect;
    private final DatabaseTime databaseTime;

    public AlbumDao(TemplateWrapper templateWrapper, DialectAlbumDao dialect,
            DatabaseTime databaseTime) {
        template = templateWrapper;
        this.dialect = dialect;
        this.databaseTime = databaseTime;
    }

    public @Nullable Album getAlbum(int id) {
        return template.queryOne("select " + QUERY_COLUMNS + """
                from album
                where id=?
                """, rowMapper, id);
    }

    public @Nullable Album getAlbum(String artistName, String albumName) {
        return template.queryOne("select " + QUERY_COLUMNS + """
                from album
                where artist=? and name=?
                """, rowMapper, artistName, albumName);
    }

    public List<Album> getAlbumsForArtist(final long offset, final long count, final String artist,
            boolean byYear, final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("artist", artist, "folders", MusicFolder.toIdList(musicFolders), "offset", offset,
                    "count", count);
        String orderWithYear = byYear ? "year is null, year, " : "";
        return template.namedQuery("select " + QUERY_COLUMNS + """
                from album
                where artist = :artist and present and folder_id in (:folders)
                order by %s album_order
                limit :count offset :offset
                """.formatted(orderWithYear), rowMapper, args);
    }

    public void updatePlayCount(String artist, String name, Instant lastPlayed, int playCount) {
        template.update("""
                update album
                set last_played = ?, play_count = ?
                where artist=? and name=?
                """, lastPlayed, playCount, artist, name);
    }

    public List<Album> getAlphabeticalAlbums(final int offset, final int count, boolean byArtist,
            boolean ignoreCase, final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("folders", MusicFolder.toIdList(musicFolders), "count", count, "offset", offset);

        String join = "";
        String order;
        if (byArtist && ignoreCase) {
            join = "left join artist on artist.present and artist.name = album.artist";
            order = "artist_order, album_order";
        } else if (byArtist && !ignoreCase) {
            join = "left join artist on artist.present and artist.name = album.artist";
            order = "artist.reading, album.name_reading";
        } else if (!byArtist && ignoreCase) {
            order = "album_order";
        } else {
            order = "album.name_reading";
        }

        return template.namedQuery("select " + prefix(QUERY_COLUMNS, "album") + """
                from album
                %s
                where album.present and album.folder_id in (:folders)
                order by %s
                limit :count offset :offset
                """.formatted(join, order), rowMapper, args);
    }

    public List<Album> getMostFrequentlyPlayedAlbums(final int offset, final int count,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("folders", MusicFolder.toIdList(musicFolders), "count", count, "offset", offset);
        return template.namedQuery("select " + QUERY_COLUMNS + """
                from album
                where play_count > 0 and present and folder_id in (:folders)
                order by play_count desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<Album> getMostRecentlyPlayedAlbums(final int offset, final int count,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("folders", MusicFolder.toIdList(musicFolders), "count", count, "offset", offset);
        return template.namedQuery("select " + QUERY_COLUMNS + """
                from album
                where last_played is not null and present and folder_id in (:folders)
                order by last_played desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<Album> getNewestAlbums(final int offset, final int count,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("folders", MusicFolder.toIdList(musicFolders), "count", count, "offset", offset);
        return template.namedQuery("select " + QUERY_COLUMNS + """
                from album
                where present and folder_id in (:folders)
                order by created desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<Album> getStarredAlbums(final int offset, final int count, final String username,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("folders", MusicFolder.toIdList(musicFolders), "count", count, "offset", offset,
                    "username", username);
        return template.namedQuery("select " + prefix(QUERY_COLUMNS, "album") + """
                from starred_album, album
                where album.id = starred_album.album_id and album.present
                        and album.folder_id in (:folders) and starred_album.username = :username
                order by starred_album.created desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<Album> getAlbumsByYear(final int offset, final int count, final int fromYear,
            final int toYear, final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("folders", MusicFolder.toIdList(musicFolders), "count", count, "offset", offset,
                    "fromYear", fromYear, "toYear", toYear);
        if (fromYear <= toYear) {
            return template.namedQuery("select " + QUERY_COLUMNS + """
                    from album
                    where present and folder_id in (:folders) and year between :fromYear and :toYear
                    order by year, album_order limit :count offset :offset
                    """, rowMapper, args);
        } else {
            return template.namedQuery("select " + QUERY_COLUMNS + """
                    from album
                    where present and folder_id in (:folders) and year between :toYear and :fromYear
                    order by year desc, album_order
                    limit :count offset :offset
                    """, rowMapper, args);
        }
    }

    public List<Album> getAlbumsByGenre(long offset, long count, List<String> genres,
            List<MusicFolder> folders) {
        return dialect.getAlbumsByGenre(offset, count, genres, folders);
    }

    public void starAlbum(int albumId, String username) {
        unstarAlbum(albumId, username);
        template.update("""
                insert into starred_album(album_id, username, created)
                values (?,?,?)
                """, albumId, username, databaseTime.now());
    }

    public void unstarAlbum(int albumId, String username) {
        template.update("""
                delete from starred_album
                where album_id=? and username=?
                """, albumId, username);
    }

    public Instant getAlbumStarredDate(int albumId, String username) {
        return template.queryForInstant("""
                select created
                from starred_album
                where album_id=? and username=?
                """, null, albumId, username);
    }
}
