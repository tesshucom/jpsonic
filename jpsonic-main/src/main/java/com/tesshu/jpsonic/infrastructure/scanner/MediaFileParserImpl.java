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
 * (C) 2026 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import static com.tesshu.jpsonic.infrastructure.scanner.ScanConstants.FAR_FUTURE;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.function.Function;

import com.tesshu.jpsonic.infrastructure.filesystem.PathInspector;
import com.tesshu.jpsonic.infrastructure.language.MetadataReadingProcessor;
import com.tesshu.jpsonic.service.metadata.MetaData;
import com.tesshu.jpsonic.service.metadata.MusicParser;
import com.tesshu.jpsonic.service.metadata.VideoParser;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Component
class MediaFileParserImpl implements MediaFileParser {

    private final MusicParser musicParser;
    private final VideoParser videoParser;
    private final StrictReadingMediaFileAnalysis mediaFileAnalysis;

    MediaFileParserImpl(MusicParser musicParser, VideoParser videoParser,
            MetadataReadingProcessor readingProcessor) {
        super();
        this.musicParser = musicParser;
        this.videoParser = videoParser;
        this.mediaFileAnalysis = readingProcessor::analyzeStrictReadingMeta;
    }

    @Override
    public void applyFile(Instant scanDate, Path path, MediaFileRecord target,
            Function<MediaFileRecord, MediaFileRecord.Type> mediaTypeDetector) {
        if (musicParser.isApplicable(path)) {
            MetaData metaData = musicParser.getMetaData(path);
            target.setArtist(metaData.getArtist());
            target.setAlbumArtist(metaData.getAlbumArtist());
            target.setAlbumName(metaData.getAlbumName());
            target.setTitle(metaData.getTitle());
            target.setDiscNumber(metaData.getDiscNumber());
            target.setTrackNumber(metaData.getTrackNumber());
            target.setGenre(metaData.getGenre());
            target.setYear(metaData.getYear());
            target.setDurationSeconds(metaData.getDurationSeconds());
            target.setBitRate(metaData.getBitRate());
            target.setVariableBitRate(metaData.isVariableBitRate());
            target.setTitleSort(metaData.getTitleSort());
            target.setAlbumSort(metaData.getAlbumSort());
            target.setAlbumSortRaw(metaData.getAlbumSort());
            target.setArtistSort(metaData.getArtistSort());
            target.setArtistSortRaw(metaData.getArtistSort());
            target.setAlbumArtistSort(metaData.getAlbumArtistSort());
            target.setAlbumArtistSortRaw(metaData.getAlbumArtistSort());
            target.setMusicBrainzReleaseId(metaData.getMusicBrainzReleaseId());
            target.setMusicBrainzRecordingId(metaData.getMusicBrainzRecordingId());
            target.setComposer(metaData.getComposer());
            target.setComposerSort(metaData.getComposerSort());
            target.setComposerSortRaw(metaData.getComposerSort());
            mediaFileAnalysis.analyze(target);
            target.setLastScanned(scanDate);
        } else if (videoParser.isApplicable(path)) {
            target.setLastScanned(FAR_FUTURE);
        } else {
            mediaFileAnalysis.analyze(target);
            target.setLastScanned(scanDate);
        }

        String format = StringUtils
            .trimToNull(StringUtils.lowerCase(PathInspector.getExtension(target.getPathString())));
        target.setFormat(format);
        try {
            target.setFileSize(Files.size(path));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        target.setMediaType(mediaTypeDetector.apply(target));
    }

    @Override
    public MediaFileRecord parseVideo(Instant scanDate, MediaFileRecord registered) {
        Path path = registered.toPath();
        /*
         * See #1368.
         *
         * The supported metadata fields are deliberately limited to those defined by
         * the MP4 and legacy QuickTime formats supported by Apache Tika.
         *
         * Although ffprobe can extract additional fields, such as sort fields and
         * MusicBrainz identifiers, these are not part of the common metadata scope.
         * Supporting them would unnecessarily tie the metadata model to the
         * capabilities of a particular parser implementation.
         *
         * Keeping the supported fields aligned with Tika's MP4 and QuickTime
         * specifications allows the parser implementation to switch between different
         * analysis methods without changing the metadata contract.
         *
         * This also preserves compatibility with older QuickTime-based video files.
         */
        if (videoParser.isApplicable(path)) {
            MetaData metaData = videoParser.getMetaData(path);
            registered.setArtist(metaData.getArtist());
            registered.setAlbumArtist(metaData.getAlbumArtist());
            registered.setAlbumName(metaData.getAlbumName());
            registered.setTitle(metaData.getTitle());
            registered.setDiscNumber(metaData.getDiscNumber());
            registered.setTrackNumber(metaData.getTrackNumber());
            registered.setGenre(metaData.getGenre());
            registered.setYear(metaData.getYear());
            registered.setDurationSeconds(metaData.getDurationSeconds());
            registered.setBitRate(metaData.getBitRate()); // ffprobe Only!
            registered.setHeight(metaData.getHeight());
            registered.setWidth(metaData.getWidth());
            // registered.setTitleSort(metaData.getTitleSort());
            // registered.setAlbumSort(metaData.getAlbumSort());
            // registered.setAlbumSortRaw(metaData.getAlbumSort());
            // registered.setArtistSort(metaData.getArtistSort());
            // registered.setArtistSortRaw(metaData.getArtistSort());
            // registered.setAlbumArtistSort(metaData.getAlbumArtistSort());
            // registered.setAlbumArtistSortRaw(metaData.getAlbumArtistSort());
            // registered.setMusicBrainzReleaseId(metaData.getMusicBrainzReleaseId());
            // registered.setMusicBrainzRecordingId(metaData.getMusicBrainzRecordingId());
            registered.setComposer(metaData.getComposer());
            // registered.setComposerSort(metaData.getComposerSort());
            // registered.setComposerSortRaw(metaData.getComposerSort());
        }
        mediaFileAnalysis.analyze(registered);
        registered.setLastScanned(scanDate);
        return registered;
    }

}
