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

import static com.tesshu.jpsonic.persistence.base.DaoUtils.nullableInstantOf;
import static com.tesshu.jpsonic.persistence.base.DaoUtils.prefix;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.infrastructure.collection.util.LegacyMap;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.persistence.api.entity.Artist;
import com.tesshu.jpsonic.persistence.base.TemplateWrapper;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Provides database services for artists.
 *
 * @author Sindre Mehus
 */
@SuppressWarnings({ "PMD.AvoidDuplicateLiterals", "PMD.FieldDeclarationsShouldBeAtStartOfClass" })
@Repository
public class ArtistDao {

    private static final String INSERT_COLUMNS = """
            name, cover_art_path, album_count, last_scanned, present, folder_id,
            sort, reading, artist_order, music_index\s
            """;
    private static final String QUERY_COLUMNS = "id, " + INSERT_COLUMNS;

    private final TemplateWrapper template;
    private final RowMapper<Artist> rowMapper;
    private final DatabaseTime databaseTime;

    public ArtistDao(TemplateWrapper templateWrapper, DatabaseTime databaseTime) {
        template = templateWrapper;
        rowMapper = new ArtistMapper();
        this.databaseTime = databaseTime;
    }

    public @Nullable Artist getArtist(String artistName) {
        return template.queryOne("select " + QUERY_COLUMNS + """
                from artist
                where name=?
                """, rowMapper, artistName);
    }

    public @Nullable Artist getArtist(final String artistName,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return null;
        }
        Map<String, Object> args = LegacyMap
            .of("name", artistName, "folders", MusicFolder.toIdList(musicFolders));

        return template.namedQueryOne("select " + QUERY_COLUMNS + """
                from artist
                where name = :name and folder_id in (:folders)
                """, rowMapper, args);
    }

    public @Nullable Artist getArtist(int id) {
        return template.queryOne("select " + QUERY_COLUMNS + """
                from artist
                where id=?
                """, rowMapper, id);
    }

    public List<Artist> getStarredArtists(final int offset, final int count, final String username,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("folders", MusicFolder.toIdList(musicFolders), "username", username, "count", count,
                    "offset", offset);

        return template.namedQuery("select " + prefix(QUERY_COLUMNS, "artist") + """
                from starred_artist, artist
                where artist.id = starred_artist.artist_id and artist.present
                        and starred_artist.username = :username and artist.folder_id in (:folders)
                order by starred_artist.created desc limit :count offset :offset
                """, rowMapper, args);
    }

    public void starArtist(int artistId, String username) {
        unstarArtist(artistId, username);
        template.update("""
                insert into starred_artist(artist_id, username, created)
                values (?,?,?)
                """, artistId, username, databaseTime.now());
    }

    public void unstarArtist(int artistId, String username) {
        template.update("""
                delete from starred_artist
                where artist_id=? and username=?
                """, artistId, username);
    }

    private static class ArtistMapper implements RowMapper<Artist> {
        @Override
        public Artist mapRow(ResultSet rs, int rowNum) throws SQLException {
            return new Artist(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4),
                    nullableInstantOf(rs.getTimestamp(5)), rs.getBoolean(6), rs.getInt(7),
                    rs.getString(8), rs.getString(9), rs.getInt(10), rs.getString(11));
        }
    }
}
