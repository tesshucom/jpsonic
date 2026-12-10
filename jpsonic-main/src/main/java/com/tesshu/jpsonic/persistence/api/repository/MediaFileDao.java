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

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.stream.Stream;

import com.tesshu.jpsonic.domain.model.MusicFolder;
import com.tesshu.jpsonic.infrastructure.collection.util.LegacyMap;
import com.tesshu.jpsonic.infrastructure.db.DatabaseTime;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile.MediaType;
import com.tesshu.jpsonic.persistence.base.DaoUtils;
import com.tesshu.jpsonic.persistence.base.TemplateWrapper;
import com.tesshu.jpsonic.persistence.param.ShuffleSelectionParam;
import org.apache.commons.lang3.StringUtils;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ObjectUtils;

/**
 * Provides database services for media files.
 *
 * @author Sindre Mehus
 */
@SuppressWarnings({ "checkstyle:OverloadMethodsDeclarationOrder", "PMD.AvoidDuplicateLiterals",
        "PMD.TooManyStaticImports", "PMD.FieldDeclarationsShouldBeAtStartOfClass" })
@Repository
public class MediaFileDao {

    /**
     * @deprecated Use {@link ScanConstants#FAR_PAST} instead.
     */
    @Deprecated(since = "115.3.0")
    private static final Instant FAR_PAST = Instant.EPOCH;

    public static final int VERSION = 15;
    private static final String QUERY_COLUMNS = DaoUtils.getQueryColumns(MediaFile.class);

    private final TemplateWrapper template;
    private final DatabaseTime databaseTime;

    private final RowMapper<MediaFile> rowMapper = DaoUtils.createRowMapper(MediaFile.class);
    private final RowMapper<MediaFile> iRowMapper = (resultSet, rowNum) -> {
        MediaFile mediaFile = rowMapper.mapRow(resultSet, rowNum);
        if (mediaFile != null) {
            mediaFile.setRownum(resultSet.getInt("irownum"));
        }
        return mediaFile;
    };

    public enum ChildOrder {
        BY_ALPHA, BY_YEAR, BY_TRACK
    }

    public MediaFileDao(TemplateWrapper templateWrapper, DatabaseTime databaseTime) {
        template = templateWrapper;
        this.databaseTime = databaseTime;
    }

    public @Nullable MediaFile getMediaFile(String path) {
        return template.queryOne("select " + QUERY_COLUMNS + """
                from media_file
                where path=?
                """, rowMapper, path);
    }

    public @Nullable MediaFile getMediaFile(@NonNull Path path) {
        return template
            .queryOne("select " + QUERY_COLUMNS + " from media_file where path=?", rowMapper,
                    path.toString());
    }

    public @Nullable MediaFile getMediaFile(int id) {
        return template.queryOne("select " + QUERY_COLUMNS + """
                from media_file
                where id=?
                """, rowMapper, id);
    }

    public List<MediaFile> getVideos(final int count, final int offset,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.VIDEO.name(), "folders",
                    MusicFolder.toPathList(musicFolders), "count", count, "offset", offset);
        return template.namedQuery("select " + QUERY_COLUMNS + """
                from media_file
                where type = :type and present and folder in (:folders)
                order by title
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<MediaFile> getChildrenOf(String path) {
        return template.query("select " + QUERY_COLUMNS + """
                from media_file
                where parent_path=? and present
                """, rowMapper, path);
    }

    public List<MediaFile> getChildrenOf(String path, long offset, long count,
            ChildOrder childOrder, MediaType... excludes) {
        Map<String, Object> args = Map
            .of("directory", MediaFile.MediaType.DIRECTORY.name(), "album",
                    MediaFile.MediaType.ALBUM.name(), "music", MediaFile.MediaType.MUSIC.name(),
                    "audiobook", MediaFile.MediaType.AUDIOBOOK.name(), "video",
                    MediaFile.MediaType.VIDEO.name(), "path", path, "offset", offset, "count",
                    count, "excludes", Stream.of(excludes).map(MediaType::name).toList());
        String typeFilter = excludes.length == 0 ? "" : "and type not in(:excludes)";
        String order = switch (childOrder) {
        case BY_ALPHA -> "media_file_order";
        case BY_YEAR -> "year is null, year, media_file_order";
        case BY_TRACK ->
            "disc_number is null, disc_number, track_number is null, track_number, media_file_order";
        };
        return template.namedQuery("select " + QUERY_COLUMNS + """
                        ,
                        case type
                            when :directory then 1
                            when :album then 2
                            when :music then 3
                            when :audiobook then 4
                            when :video then 5
                        end as type_order
                from media_file
                where parent_path=:path and present
                %s
                order by type_order, %s
                offset :offset limit :count
                """.formatted(typeFilter, order), rowMapper, args);
    }

    public List<MediaFile> getSongsForAlbum(final long offset, final long count, String albumArtist,
            String album) {
        return template
            .query("select " + QUERY_COLUMNS + """
                    from media_file
                    where album_artist=? and album=? and present and type in (?,?,?)
                    order by track_number
                    limit ? offset ?
                    """, rowMapper, albumArtist, album, MediaType.MUSIC.name(),
                    MediaType.AUDIOBOOK.name(), MediaType.PODCAST.name(), count, offset);
    }

    public List<MediaFile> getFilesInPlaylist(int playlistId, long offset, long count) {
        return template.query("select " + prefix(QUERY_COLUMNS, "media_file") + """
                from playlist_file, media_file
                where media_file.id = playlist_file.media_file_id
                        and playlist_file.playlist_id = ? and present
                order by playlist_file.id
                limit ? offset ?
                """, rowMapper, playlistId, count, offset);
    }

    public @Nullable MediaFile getArtistByName(final String name,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return null;
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.DIRECTORY.name(), "name", name, "folders",
                    MusicFolder.toPathList(musicFolders));
        return template.namedQueryOne("select " + QUERY_COLUMNS + """
                from media_file
                where type = :type and artist = :name and present and folder in (:folders)
                """, rowMapper, args);
    }

    public List<MediaFile> getMostFrequentlyPlayedAlbums(final int offset, final int count,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.ALBUM.name(), "folders",
                    MusicFolder.toPathList(musicFolders), "count", count, "offset", offset);

        return template.namedQuery("select " + QUERY_COLUMNS + """
                from media_file
                where type = :type and play_count > 0 and present and folder in (:folders)
                order by play_count desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<MediaFile> getMostRecentlyPlayedAlbums(final int offset, final int count,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.ALBUM.name(), "folders",
                    MusicFolder.toPathList(musicFolders), "count", count, "offset", offset);
        return template.namedQuery("select " + QUERY_COLUMNS + """
                from media_file
                where type = :type and last_played is not null
                        and present and folder in (:folders)
                order by last_played desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<MediaFile> getNewestAlbums(final int offset, final int count,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.ALBUM.name(), "folders",
                    MusicFolder.toPathList(musicFolders), "count", count, "offset", offset);

        return template.namedQuery("select " + QUERY_COLUMNS + """
                from media_file
                where type = :type and folder in (:folders) and present
                order by created desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<MediaFile> getAlphabeticalAlbums(final int offset, final int count,
            boolean byArtist, final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.ALBUM.name(), "folders",
                    MusicFolder.toPathList(musicFolders), "count", count, "offset", offset);
        String namedQuery = "select " + QUERY_COLUMNS + """
                from media_file
                where type = :type and folder in (:folders) and present
                order by media_file_order
                limit :count offset :offset
                """;
        if (byArtist) {
            namedQuery = "select distinct " + prefix(QUERY_COLUMNS, "al") + """
                            , ar.media_file_order as ar_order, al.media_file_order as al_order
                    from media_file al
                    join media_file ar
                    on ar.path = al.parent_path
                    where al.type = :type and al.folder in (:folders) and al.present
                    order by ar_order, al_order
                    limit :count offset :offset
                    """;
        }

        return template.namedQuery(namedQuery, rowMapper, args);
    }

    public List<MediaFile> getAlbumsByYear(final int offset, final int count, final int fromYear,
            final int toYear, final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.ALBUM.name(), "folders",
                    MusicFolder.toPathList(musicFolders), "fromYear", fromYear, "toYear", toYear,
                    "count", count, "offset", offset);

        if (fromYear <= toYear) {
            return template.namedQuery("select " + QUERY_COLUMNS + """
                    from media_file
                    where type = :type and folder in (:folders) and present
                            and year between :fromYear and :toYear
                    order by year, media_file_order
                    limit :count offset :offset
                    """, rowMapper, args);
        } else {
            return template.namedQuery("select " + QUERY_COLUMNS + """
                    from media_file
                    where type = :type and folder in (:folders) and present
                            and year between :toYear and :fromYear
                    order by year desc, media_file_order
                    limit :count offset :offset
                    """, rowMapper, args);
        }
    }

    public List<MediaFile> getSongsByArtist(String artist, int offset, int count) {
        return template
            .query("select " + QUERY_COLUMNS + """
                    from media_file
                    where type in (?,?,?) and artist=? and present
                    limit ? offset ?
                    """, rowMapper, MediaFile.MediaType.MUSIC.name(),
                    MediaFile.MediaType.PODCAST.name(), MediaFile.MediaType.AUDIOBOOK.name(),
                    artist, count, offset);
    }

    public @Nullable MediaFile getSongByArtistAndTitle(final String artist, final String title,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty() || StringUtils.isBlank(title) || StringUtils.isBlank(artist)) {
            return null;
        }
        Map<String, Object> args = LegacyMap
            .of("artist", artist, "title", title, "type", MediaFile.MediaType.MUSIC.name(),
                    "folders", MusicFolder.toPathList(musicFolders));
        return template.namedQueryOne("select " + QUERY_COLUMNS + """
                from media_file
                where artist = :artist and title = :title
                        and type = :type and present and folder in (:folders)
                """, rowMapper, args);
    }

    public List<MediaFile> getStarredAlbums(final int offset, final int count,
            final String username, final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.ALBUM.name(), "folders",
                    MusicFolder.toPathList(musicFolders), "username", username, "count", count,
                    "offset", offset);
        return template.namedQuery("select " + prefix(QUERY_COLUMNS, "m") + """
                from starred_media_file, media_file m
                where m.id = starred_media_file.media_file_id and m.present
                        and m.type = :type and m.folder in (:folders)
                        and starred_media_file.username = :username
                order by starred_media_file.created desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<MediaFile> getStarredDirectories(final int offset, final int count,
            final String username, final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.DIRECTORY.name(), "folders",
                    MusicFolder.toPathList(musicFolders), "username", username, "count", count,
                    "offset", offset);
        return template.namedQuery("select " + prefix(QUERY_COLUMNS, "m") + """
                from starred_media_file, media_file m
                where m.id = starred_media_file.media_file_id and m.present
                        and m.type = :type and starred_media_file.username = :username
                        and m.folder in (:folders)
                order by starred_media_file.created desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<MediaFile> getStarredFiles(final int offset, final int count, final String username,
            final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("types", Arrays
                .asList(MediaFile.MediaType.MUSIC.name(), MediaFile.MediaType.PODCAST.name(),
                        MediaFile.MediaType.AUDIOBOOK.name(), MediaFile.MediaType.VIDEO.name()),
                    "folders", MusicFolder.toPathList(musicFolders), "username", username, "count",
                    count, "offset", offset);
        return template.namedQuery("select " + prefix(QUERY_COLUMNS, "m") + """
                from starred_media_file, media_file m
                where m.id = starred_media_file.media_file_id and m.present and m.type in (:types)
                        and starred_media_file.username = :username and m.folder in (:folders)
                order by starred_media_file.created desc
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<MediaFile> getRandomSongs(ShuffleSelectionParam criteria, final String username) {

        if (criteria.getMusicFolders().isEmpty()) {
            return Collections.emptyList();
        }

        RandomSongsQueryBuilder queryBuilder = new RandomSongsQueryBuilder(criteria);

        Map<String, Object> args = LegacyMap
            .of("folders", MusicFolder.toPathList(criteria.getMusicFolders()), "username", username,
                    "fromYear", criteria.getFromYear(), "toYear", criteria.getToYear(), "genres",
                    criteria.getGenres(), "minLastPlayed", criteria.getMinLastPlayedDate(),
                    "maxLastPlayed", criteria.getMaxLastPlayedDate(), "minAlbumRating",
                    criteria.getMinAlbumRating(), "maxAlbumRating", criteria.getMaxAlbumRating(),
                    "minPlayCount", criteria.getMinPlayCount(), "maxPlayCount",
                    criteria.getMaxPlayCount(), "starred", criteria.isShowStarredSongs(),
                    "unstarred", criteria.isShowUnstarredSongs(), "format", criteria.getFormat());

        return template.namedQuery(queryBuilder.build(), rowMapper, args);
    }

    public int getPlayedAlbumCount(final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return 0;
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.ALBUM.name(), "folders",
                    MusicFolder.toPathList(musicFolders));
        return template.namedQueryForInt("""
                select count(*)
                from media_file
                where type = :type and play_count > 0 and present and folder in (:folders)
                """, 0, args);
    }

    public int getStarredAlbumCount(final String username, final List<MusicFolder> musicFolders) {
        if (musicFolders.isEmpty()) {
            return 0;
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.ALBUM.name(), "folders",
                    MusicFolder.toPathList(musicFolders), "username", username);
        return template.namedQueryForInt("""
                select count(*)
                from starred_media_file, media_file
                where media_file.id = starred_media_file.media_file_id
                        and media_file.type = :type
                        and media_file.present and media_file.folder in (:folders)
                        and starred_media_file.username = :username
                """, 0, args);
    }

    @Transactional
    public void starMediaFile(int id, String username) {
        unstarMediaFile(id, username);
        template.update("""
                insert into starred_media_file(media_file_id, username, created)
                values (?,?,?)
                """, id, username, databaseTime.now());
    }

    public void unstarMediaFile(int id, String username) {
        template.update("""
                delete from
                starred_media_file
                where media_file_id=? and username=?
                """, id, username);
    }

    public @Nullable Instant getMediaFileStarredDate(int id, String username) {
        return template.queryForInstant("""
                select created
                from starred_media_file
                where media_file_id=? and username=?
                """, null, id, username);
    }

    public List<MediaFile> getRandomSongsForAlbumArtist(int limit, String albumArtist,
            List<MusicFolder> musicFolders,
            BiFunction<Integer, Integer, List<Integer>> randomCallback) {
        String type = MediaType.MUSIC.name();

        /* Run the query twice. */

        /*
         * Get the number of records that match the conditions, to generate a set of
         * random numbers according to the number. Therefore, if the number of cases at
         * this time is too large, the subsequent performance is likely to be affected.
         * If the number isn't too large, it doesn't matter much.
         */
        int countAll = template.queryForInt("""
                select count(*)
                from media_file
                where present and type = ? and album_artist = ?
                """, 0, type, albumArtist);
        if (0 == countAll) {
            return Collections.emptyList();
        }

        List<Integer> randomRownum = randomCallback.apply(countAll, limit);

        Map<String, Object> args = LegacyMap
            .of("type", type, "artist", albumArtist, "randomRownum", randomRownum, "limit", limit);

        /*
         * Perform a conditional search and add a row number. Returns the result whose
         * row number is included in the random number set.<p> There are some technical
         * barriers to this query.<p> (1) It must be a row number acquisition method
         * that can be executed in all DBs.<br> (2) It is simpler to join using UNNEST.
         * However, hsqldb traditionally has a problem with UNNEST, and the operation
         * specification differs depending on the version. In addition, compatibility of
         * each DB may be affected.<p> Therefore, we use a very primitive query that
         * combines COUNT and IN here.<p> IN allows you to get the smallest song subset
         * corresponding to random numbers, but unlike JOIN&UNNEST, the order of random
         * numbers is destroyed.
         */
        List<MediaFile> tmpResult = template.namedQuery("select " + QUERY_COLUMNS + """
                        , foo.irownum
                from
                        (select
                                (select count(id)
                                from media_file
                                where id < boo.id and type = :type
                                        and album_artist = :artist) as irownum,
                                boo.*
                        from
                                (select *
                                from media_file
                                where type = :type and album_artist = :artist) boo) as foo
                        where foo.irownum in ( :randomRownum )
                limit :limit
                """, iRowMapper, args);

        /* Restore the order lost in IN. */
        Map<Integer, MediaFile> map = LegacyMap.of();
        tmpResult.forEach(m -> map.put(m.getRownum(), m));
        List<MediaFile> result = new ArrayList<>();
        randomRownum.forEach(i -> {
            MediaFile m = map.get(i);
            if (!ObjectUtils.isEmpty(m)) {
                result.add(m);
            }
        });

        return Collections.unmodifiableList(result);
    }

    static class RandomSongsQueryBuilder {

        private final ShuffleSelectionParam criteria;

        RandomSongsQueryBuilder(ShuffleSelectionParam criteria) {
            this.criteria = criteria;
        }

        String build() {
            StringBuilder query = new StringBuilder(1024); // 988 + param
            query
                .append("select ")
                .append(prefix(QUERY_COLUMNS, "media_file"))
                .append("from media_file");
            getIfJoinStarred().ifPresent(query::append);
            getIfJoinAlbumRating().ifPresent(query::append);
            query.append(" where media_file.present and media_file.type = 'MUSIC'");
            getFolderCondition().ifPresent(query::append);
            getGenreCondition().ifPresent(query::append);
            getFormatCondition().ifPresent(query::append);
            getFromYearCondition().ifPresent(query::append);
            getToYearCondition().ifPresent(query::append);
            getMinLastPlayedDateCondition().ifPresent(query::append);
            getMaxLastPlayedDateCondition().ifPresent(query::append);
            getMinAlbumRatingCondition().ifPresent(query::append);
            getMaxAlbumRatingCondition().ifPresent(query::append);
            getMinPlayCountCondition().ifPresent(query::append);
            getMaxPlayCountCondition().ifPresent(query::append);
            getShowStarredSongsCondition().ifPresent(query::append);
            getShowUnstarredSongsCondition().ifPresent(query::append);
            query.append(" order by rand() limit ").append(criteria.getCount());
            return query.toString();
        }

        Optional<String> getIfJoinStarred() {
            boolean joinStarred = criteria.isShowStarredSongs() ^ criteria.isShowUnstarredSongs();
            if (joinStarred) {
                return Optional.of("""
                        \sleft outer join starred_media_file \
                        on media_file.id = starred_media_file.media_file_id \
                        and starred_media_file.username = :username\
                        """);
            }
            return Optional.empty();
        }

        Optional<String> getIfJoinAlbumRating() {
            boolean joinAlbumRating = criteria.getMinAlbumRating() != null
                    || criteria.getMaxAlbumRating() != null;
            if (joinAlbumRating) {
                return Optional.of("""
                         left outer join media_file media_album \
                        on media_album.type = 'ALBUM' and media_album.album = media_file.album \
                        and media_album.artist = media_file.artist \
                        left outer join user_rating \
                        on user_rating.path = media_album.path and user_rating.username = :username\
                        """);
            }
            return Optional.empty();
        }

        Optional<String> getFolderCondition() {
            if (!criteria.getMusicFolders().isEmpty()) {
                return Optional.of(" and media_file.folder in (:folders)");
            }
            return Optional.empty();
        }

        Optional<String> getGenreCondition() {
            if (criteria.getGenres() != null) {
                return Optional.of(" and media_file.genre in (:genres)");
            }
            return Optional.empty();
        }

        Optional<String> getFormatCondition() {
            if (criteria.getFormat() != null) {
                return Optional.of(" and media_file.format = :format");
            }
            return Optional.empty();
        }

        Optional<String> getFromYearCondition() {
            if (criteria.getFromYear() != null) {
                return Optional.of(" and media_file.year >= :fromYear");
            }
            return Optional.empty();
        }

        Optional<String> getToYearCondition() {
            if (criteria.getToYear() != null) {
                return Optional.of(" and media_file.year <= :toYear");
            }
            return Optional.empty();
        }

        Optional<String> getMinLastPlayedDateCondition() {
            if (criteria.getMinLastPlayedDate() != null) {
                return Optional.of(" and media_file.last_played >= :minLastPlayed");
            }
            return Optional.empty();
        }

        Optional<String> getMaxLastPlayedDateCondition() {
            if (criteria.getMaxLastPlayedDate() != null) {
                if (criteria.getMinLastPlayedDate() == null) {
                    return Optional
                        .of(" and (media_file.last_played is null or media_file.last_played <= :maxLastPlayed)");
                } else {
                    return Optional.of(" and media_file.last_played <= :maxLastPlayed");
                }
            }
            return Optional.empty();
        }

        Optional<String> getMinAlbumRatingCondition() {
            if (criteria.getMinAlbumRating() != null) {
                return Optional.of(" and user_rating.rating >= :minAlbumRating");
            }
            return Optional.empty();
        }

        Optional<String> getMaxAlbumRatingCondition() {
            if (criteria.getMaxAlbumRating() != null) {
                if (criteria.getMinAlbumRating() == null) {
                    return Optional
                        .of(" and (user_rating.rating is null or user_rating.rating <= :maxAlbumRating)");
                } else {
                    return Optional.of(" and user_rating.rating <= :maxAlbumRating");
                }
            }
            return Optional.empty();
        }

        Optional<String> getMinPlayCountCondition() {
            if (criteria.getMinPlayCount() != null) {
                return Optional.of(" and media_file.play_count >= :minPlayCount");
            }
            return Optional.empty();
        }

        Optional<String> getMaxPlayCountCondition() {
            if (criteria.getMaxPlayCount() != null) {
                if (criteria.getMinPlayCount() == null) {
                    return Optional
                        .of(" and (media_file.play_count is null or media_file.play_count <= :maxPlayCount)");
                } else {
                    return Optional.of(" and media_file.play_count <= :maxPlayCount");
                }
            }
            return Optional.empty();
        }

        Optional<String> getShowStarredSongsCondition() {
            if (criteria.isShowStarredSongs() && !criteria.isShowUnstarredSongs()) {
                return Optional.of(" and starred_media_file.id is not null");
            }
            return Optional.empty();
        }

        Optional<String> getShowUnstarredSongsCondition() {
            if (criteria.isShowUnstarredSongs() && !criteria.isShowStarredSongs()) {
                return Optional.of(" and starred_media_file.id is null");
            }
            return Optional.empty();
        }
    }

    public void resetLastScanned(@Nullable Integer id) {
        String query = """
                update media_file
                set last_scanned = ?, children_last_updated = ?
                where present
                """;
        if (id == null) {
            template.update(query, FAR_PAST, FAR_PAST);
        } else {
            template.update(query + " and id = ?", FAR_PAST, FAR_PAST, id);
        }
    }

    public void updatePlayCount(String pathString, Instant lastPlayed, int playCount) {
        template.update("""
                update media_file
                set last_played = ?, play_count = ?
                where path=?
                """, lastPlayed, playCount, pathString);
    }

    public List<MediaFile> getAlbumsByGenre(final long offset, long count,
            final List<String> genres, final List<MusicFolder> musicFolders) {

        if (musicFolders.isEmpty() || genres.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("type", MediaFile.MediaType.ALBUM.name(), "genres", genres, "folders",
                    MusicFolder.toPathList(musicFolders), "count", count, "offset", offset);
        return template.namedQuery("select " + QUERY_COLUMNS + """
                from media_file
                where type = :type and folder in (:folders) and present and genre in (:genres)
                order by media_file_order
                limit :count offset :offset
                """, rowMapper, args);
    }

    public List<MediaFile> getSongsByGenre(List<String> genres, long offset, long count,
            List<MusicFolder> musicFolders, List<MediaFile.MediaType> types) {
        if (musicFolders.isEmpty() || genres.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Object> args = LegacyMap
            .of("types", types.stream().map(MediaFile.MediaType::name).toList(), "genres", genres,
                    "count", count, "offset", offset, "folders",
                    MusicFolder.toPathList(musicFolders));
        return template.namedQuery("select " + prefix(QUERY_COLUMNS, "s") + """
                , al.media_file_order = -1 as is_under_root
                from media_file s
                join media_file al
                on s.parent_path = al.path
                left join media_file ar
                on al.parent_path = ar.path
                join music_folder
                on s.folder = music_folder.path
                where s.type in (:types) and s.genre in (:genres)
                        and s.present and s.folder in (:folders)
                order by is_under_root, ar.media_file_order, al.media_file_order,
                        folder_order, s.media_file_order, s.track_number
                limit :count offset :offset
                """, rowMapper, args);
    }
}
