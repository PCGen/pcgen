/*
 * Copyright 2026 Vest <Vest@users.noreply.github.com>
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */
package pcgen.io;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

import pcgen.util.Logging;

/**
 * Replaces complete files atomically on filesystems supporting atomic moves. Content is staged
 * on the destination filesystem, with the original retained until replacement succeeds.
 * File content and metadata are forced before replacement; directory synchronization is attempted
 * on POSIX filesystems afterward. Java does not provide portable directory synchronization on
 * Windows, or guarantees for network storage and cloud synchronization.
 *
 * <p>Metadata such as tags is retained where Java NIO's copy provider supports it. Writing the
 * staged content sets its last-modified time; creation time is left to the provider. Access
 * restrictions use only Java NIO attribute views. The macOS provider does not expose ACLs:
 * original file ACLs may be lost on replacement, and inherited directory ACLs cannot be inspected
 * or removed. Owner-only directory permissions therefore do not guarantee private staging on
 * every platform.
 *
 * <p>Cleanup failures are suppressed onto the save exception, or logged if replacement already
 * succeeded. Process termination can leave a staging directory. Independent processes
 * must coordinate their saves separately; this class serializes saves only within this JVM.
 */
public final class SafeFileWriter
{
	private static final String BACKUP_SUFFIX = ".bak"; //$NON-NLS-1$

	/** Supplies the content of a file being saved. */
	@FunctionalInterface
	public interface Content
	{
		/**
		 * Writes the complete file content.
		 *
		 * @param writer the UTF-8 writer for the new file
		 * @throws IOException if the content cannot be written; the target is then left unchanged
		 */
		void writeTo(Writer writer) throws IOException;
	}

	private SafeFileWriter()
	{
	}

	/** Creates a required backup immediately before the saved file is replaced. */
	@FunctionalInterface
	public interface Backup
	{
		/**
		 * Creates the backup of the version about to be replaced.
		 * @throws IOException if the backup cannot be created and the save must abort
		 */
		void create() throws IOException;
	}

	/**
	 * Replaces {@code target} with the given UTF-8 content. Until the final rename the target keeps
	 * its old content. Failures before replacement leave the target unchanged and attempt to remove
	 * staged content. Existing metadata is copied where supported by the host provider, with access
	 * rules verified where Java exposes them. Existing symlinks are followed; dangling symlinks and
	 * Unix hard-linked targets are rejected. New POSIX files use default creation permissions;
	 * new files on ACL-only filesystems inherit the staging directory's owner-only ACL.
	 *
	 * @param target  the file to create or replace
	 * @param content writes the new content
	 * @throws IOException if the content cannot be written or the target cannot be replaced
	 */
	public static void write(Path target, Content content) throws IOException
	{
		write(target, content, null);
	}

	/**
	 * Serializes staging, backup, and replacement within this JVM. A backup is attempted only
	 * after the new content has been written successfully; other processes need their own coordination.
	 *
	 * @param target the file to create or replace
	 * @param content supplies the complete new content
	 * @param backup the backup operation, or {@code null} when no backup is requested
	 * @throws IOException if staging, backup, or replacement fails
	 */
	public static synchronized void write(Path target, Content content, Backup backup) throws IOException
	{
		Path absoluteTarget = resolveTarget(target);
		try (TemporarySaveFile stage = TemporarySaveFile.create(absoluteTarget.getParent()))
		{
			Path temp = stage.file();
			prepareReplacement(absoluteTarget, temp);
			try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
				Writer writer = new BufferedWriter(Channels.newWriter(channel, StandardCharsets.UTF_8)))
			{
				content.writeTo(writer);
				writer.flush();
				channel.force(true);
			}
			if (backup != null)
			{
				backup.create();
			}
			replace(temp, absoluteTarget);
			stage.committed();
		}
		syncDirectory(absoluteTarget.getParent());
	}

	/** Resolves existing symlinks; dangling links fail instead of being replaced by regular files. */
	private static Path resolveTarget(Path target) throws IOException
	{
		Path absolute = target.toAbsolutePath();
		try
		{
			return absolute.toRealPath();
		}
		catch (NoSuchFileException e)
		{
			if (Files.isSymbolicLink(absolute))
			{
				throw e;
			}
			return absolute.getParent().toRealPath().resolve(absolute.getFileName());
		}
	}

	/**
	 * Copies {@code file} to {@code backupDir} as {@code <name>.bak}, replacing an older backup.
	 * The file itself is not moved, so it stays in place if the backup fails.
	 *
	 * @param file      the file to back up
	 * @param backupDir the folder for the backup; created if missing
	 * @return the backup file
	 * @throws IOException if the backup cannot be written
	 */
	public static synchronized Path backup(Path file, Path backupDir) throws IOException
	{
		createBackupDirectories(backupDir);
		Path backup = backupDir.resolve(file.getFileName().toString() + BACKUP_SUFFIX).toAbsolutePath();
		try (TemporarySaveFile stage = TemporarySaveFile.create(backup.getParent()))
		{
			FileMetadata.copy(file, stage.file());
			try (FileChannel channel = FileChannel.open(stage.file(), StandardOpenOption.WRITE))
			{
				channel.force(true);
			}
			replace(stage.file(), backup);
			stage.committed();
		}
		syncDirectory(backup.getParent());
		return backup;
	}

	/** Creates missing backup directories and synchronizes their new links from the existing ancestor down. */
	private static void createBackupDirectories(Path directory) throws IOException
	{
		List<Path> parents = new ArrayList<>();
		for (Path missing = directory.toAbsolutePath(); Files.notExists(missing); missing = missing.getParent())
		{
			parents.add(missing.getParent());
		}
		Files.createDirectories(directory);
		for (Path parent : parents.reversed())
		{
			syncDirectory(parent);
		}
	}

	/** Reports sync failures without misreporting an already committed replacement as a failed save. */
	private static void syncDirectory(Path directory)
	{
		try
		{
			if (Files.getFileStore(directory).supportsFileAttributeView("posix"))
			{
				try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ))
				{
					channel.force(true);
				}
			}
		}
		catch (IOException | RuntimeException e)
		{
			Logging.log(Logging.WARNING, "Could not synchronize the save directory with storage", e);
		}
	}

	/** Stages the original attributes before writing, retaining ACLs and extended attributes the provider can copy. */
	private static void prepareReplacement(Path from, Path to) throws IOException
	{
		if (!Files.exists(from))
		{
			Files.createFile(to);
			return;
		}
		if (!Files.isRegularFile(from) || !Files.isWritable(from))
		{
			throw new AccessDeniedException(from.toString(), null, "The save target must be a writable regular file");
		}
		if (from.getFileSystem().supportedFileAttributeViews().contains("unix")
			&& ((Number) Files.getAttribute(from, "unix:nlink")).intValue() > 1)
		{
			throw new IOException("The save target has multiple hard links; save to a new file to avoid breaking them");
		}
		FileMetadata.copy(from, to);
	}

	private static void replace(Path temp, Path target) throws IOException
	{
		Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
	}
}
