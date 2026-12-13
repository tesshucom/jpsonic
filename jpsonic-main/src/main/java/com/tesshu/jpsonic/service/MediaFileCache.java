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
 * (C) 2018 tesshucom
 */

package com.tesshu.jpsonic.service;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import com.tesshu.jpsonic.domain.event.lifecycle.ScanFinishedEvent;
import com.tesshu.jpsonic.domain.event.lifecycle.ScanStartedEvent;
import com.tesshu.jpsonic.persistence.api.entity.MediaFile;
import net.sf.ehcache.Ehcache;
import net.sf.ehcache.Element;
import net.sf.ehcache.Status;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * @deprecated The cache is unlikely to provide meaningful reuse in most usage
 *             scenarios, while adding architectural complexity.
 */
@Deprecated
@Component
public class MediaFileCache {

    private final Ehcache mediaFileMemoryCache;
    private final AtomicBoolean enabled;

    public MediaFileCache(@Qualifier("mediaFileMemoryCache") Ehcache mediaFileMemoryCache) {
        super();
        this.mediaFileMemoryCache = mediaFileMemoryCache;
        enabled = new AtomicBoolean(true);
    }

    boolean isEnabled() {
        return enabled.get();
    }

    public void setEnabled(boolean enabled) {
        this.enabled.set(enabled);
        if (!isEnabled()) {
            removeAll();
        }
    }

    public void put(Path path, MediaFile mediaFile) {
        if (isEnabled() && mediaFileMemoryCache.getStatus() == Status.STATUS_ALIVE) {
            mediaFileMemoryCache.put(new Element(path, mediaFile));
        }
    }

    @Nullable
    public MediaFile get(Path path) {
        if (!isEnabled() || mediaFileMemoryCache.getStatus() != Status.STATUS_ALIVE) {
            return null;
        }
        Element element = mediaFileMemoryCache.get(path);
        return element == null ? null : (MediaFile) element.getObjectValue();
    }

    public void removeAll() {
        if (mediaFileMemoryCache.getStatus() == Status.STATUS_ALIVE) {
            mediaFileMemoryCache.removeAll();
        }
    }

    public boolean remove(Path path) {
        return mediaFileMemoryCache.getStatus() == Status.STATUS_ALIVE
                && mediaFileMemoryCache.remove(path);
    }

    @EventListener
    void onScanStartedEvent(ScanStartedEvent e) {
        setEnabled(false);
    }

    @EventListener
    void onScanFinishedEvent(ScanFinishedEvent e) {
        setEnabled(true);
    }
}
