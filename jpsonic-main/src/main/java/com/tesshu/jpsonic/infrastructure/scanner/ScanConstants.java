/*
 * This file is part of Jpsonic.
 *
 * Jpsonic is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Jpsonic is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General License for more details.
 *
 * You should have received a copy of the GNU General License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 *
 * (C) 2025 tesshucom
 */

package com.tesshu.jpsonic.infrastructure.scanner;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;

import com.tesshu.jpsonic.domain.model.ScanEvent;

/**
 * Defines shared scan-related constants used across scan procedures and support
 * classes.
 *
 * <p>
 * {@code ScanConstants} centralizes commonly used static values that control
 * scan flow, logging frequency, wait intervals, batch sizes, and predefined
 * messages. These constants help maintain consistency, avoid duplication, and
 * clarify the behavior of various scan operations.
 *
 * <h3>Typical Use Cases</h3>
 * <ul>
 * <li>{@link #SCAN_LOG_INTERVAL} Determines how frequently scan log entries
 * should be written (in steps or units)</li>
 * <li>{@link #EXPUNGE_WAIT_INTERVAL} Defines the wait interval (in
 * milliseconds) between expunge operations</li>
 * <li>{@link #EXPUNGE_BATCH_SIZE} Specifies the number of records to delete per
 * batch during cleanup</li>
 * <li>{@link #MSG_SKIP}, {@link #MSG_UNNECESSARY} Standardized message strings
 * for skipped or unnecessary scan results</li>
 * <li>{@link #ACQUISITION_MAX} Sets the maximum number of items to acquire
 * (e.g., during metadata fetch)</li>
 * <li>{@link #REPEAT_WAIT_MILLISECONDS} Wait time used during repeat-wait loops
 * within scan logic</li>
 * </ul>
 *
 * <p>
 * This class is static-only and not intended for instantiation.
 */
final class ScanConstants {

    // ------------------------------------------------------------------------------------
    // Logging and Scan Event Emission
    // ------------------------------------------------------------------------------------

    /**
     * Number of parsed media files between scan event emissions and log messages.
     * <p>
     * For every {@code SCAN_LOG_INTERVAL} media files scanned, the scanner logs
     * progress and emits a {@link ScanEvent.Type#SCANNED_COUNT} event.
     * </p>
     */
    static final int SCAN_LOG_INTERVAL = 250;

    // ------------------------------------------------------------------------------------
    // Expunge Behavior
    // ------------------------------------------------------------------------------------

    /**
     * Wait interval (in milliseconds) after every expunge batch to reduce CPU
     * strain.
     */
    static final int EXPUNGE_WAIT_INTERVAL = 20_000;

    /**
     * Maximum number of items to delete in a single expunge batch.
     */
    static final int EXPUNGE_BATCH_SIZE = 1_000;

    // ------------------------------------------------------------------------------------
    // Skip Message Constants
    // ------------------------------------------------------------------------------------

    /**
     * Message used when a scan step is skipped due to user or system settings.
     */
    static final String MSG_SKIP = "Skipped by the settings.";

    /**
     * Message used when a scan step is skipped because the operation was deemed
     * unnecessary.
     */
    static final String MSG_UNNECESSARY = "Skipped as it is not needed.";

    // ------------------------------------------------------------------------------------
    // Full Scan Phase Definitions
    // ------------------------------------------------------------------------------------

    /**
     * Ordered list of all phases executed during a full scan procedure.
     * <p>
     * Used to determine current phase, progress tracking, and conditional
     * branching.
     * </p>
     */
    static final List<ScanEvent.Type> SCAN_PHASE_ALL = Arrays
        .asList(ScanEvent.Type.BEFORE_SCAN, ScanEvent.Type.MUSIC_FOLDER_CHECK,
                ScanEvent.Type.PARSE_FILE_STRUCTURE, ScanEvent.Type.PARSE_VIDEO,
                ScanEvent.Type.PARSE_PODCAST, ScanEvent.Type.CLEAN_UP_FILE_STRUCTURE,
                ScanEvent.Type.PARSE_ALBUM, ScanEvent.Type.UPDATE_SORT_OF_ALBUM,
                ScanEvent.Type.UPDATE_ORDER_OF_ALBUM, ScanEvent.Type.UPDATE_SORT_OF_ARTIST,
                ScanEvent.Type.UPDATE_ORDER_OF_ARTIST, ScanEvent.Type.UPDATE_ORDER_OF_SONG,
                ScanEvent.Type.REFRESH_ALBUM_ID3, ScanEvent.Type.UPDATE_ORDER_OF_ALBUM_ID3,
                ScanEvent.Type.REFRESH_ARTIST_ID3, ScanEvent.Type.UPDATE_ORDER_OF_ARTIST_ID3,
                ScanEvent.Type.UPDATE_ALBUM_COUNTS, ScanEvent.Type.UPDATE_GENRE_MASTER,
                ScanEvent.Type.RUN_STATS, ScanEvent.Type.IMPORT_PLAYLISTS,
                ScanEvent.Type.CHECKPOINT, ScanEvent.Type.AFTER_SCAN);

    // ------------------------------------------------------------------------------------
    // Acquisition and Wait Timing
    // ------------------------------------------------------------------------------------

    /**
     * Maximum number of records to acquire in a single batch (e.g., from database).
     */
    static final int ACQUISITION_MAX = 10_000;

    /**
     * Time in milliseconds to pause during long-running operations (e.g., after
     * each batch).
     */
    static final int REPEAT_WAIT_MILLISECONDS = 50;

    // ------------------------------------------------------------------------------------
    // Time Boundary and Precision
    // ------------------------------------------------------------------------------------

    /*
     * Represents a "far past timestamp". A flag value that may be used as an
     * initial value or when forcibly scanning. To avoid ArithmeticException,
     * Instant.MIN is not used. https://bugs.openjdk.org/browse/JDK-8169532
     */
    static final Instant FAR_PAST = Instant.EPOCH;

    /*
     * Represents a "time stamp in the far future". May be used as a flag value if
     * parsing is not complete. Many databases use a maximum value of 9999–12–31
     * 23:59:59 (instead of Long.MAX). However HSQLDB doesn't seem to accept it.
     */
    static final Instant FAR_FUTURE = ZonedDateTime
        .of(9999, 12, 31, 0, 0, 0, 0, ZoneOffset.UTC)
        .toInstant()
        .truncatedTo(ChronoUnit.MILLIS);

    private ScanConstants() {
        throw new AssertionError("ScanConstants should not be instantiated.");
    }
}
