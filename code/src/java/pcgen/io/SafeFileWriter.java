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
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/**
 * Saves files so that a failure or crash never leaves a partly written or missing file:
 * the content goes to a temporary file in the same folder, which then replaces the target.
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

	/**
	 * Replaces {@code target} with the given UTF-8 content. Until the final rename the target keeps
	 * its old content; on failure the temporary file is removed and the target is untouched. An
	 * existing target's POSIX permissions are kept.
	 *
	 * @param target  the file to create or replace
	 * @param content writes the new content
	 * @throws IOException if the content cannot be written or the target cannot be replaced
	 */
	public static void write(Path target, Content content) throws IOException
	{
		Path absoluteTarget = target.toAbsolutePath();
		Path temp = absoluteTarget.resolveSibling(
			'.' + absoluteTarget.getFileName().toString() + '.' + UUID.randomUUID() + ".tmp"); //$NON-NLS-1$
		try
		{
			// CREATE_NEW applies the default permissions, as a directly created file would get.
			try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
				Writer writer = new BufferedWriter(Channels.newWriter(channel, StandardCharsets.UTF_8)))
			{
				content.writeTo(writer);
				writer.flush();
				channel.force(true);
			}
			copyPermissions(absoluteTarget, temp);
			replace(temp, absoluteTarget);
		}
		catch (IOException | RuntimeException e)
		{
			Files.deleteIfExists(temp);
			throw e;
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
	public static Path backup(Path file, Path backupDir) throws IOException
	{
		Files.createDirectories(backupDir);
		Path backup = backupDir.resolve(file.getFileName().toString() + BACKUP_SUFFIX);
		Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
		return backup;
	}

	private static void copyPermissions(Path from, Path to) throws IOException
	{
		if (Files.exists(from) && Files.getFileStore(to).supportsFileAttributeView("posix")) //$NON-NLS-1$
		{
			Files.setPosixFilePermissions(to, Files.getPosixFilePermissions(from));
		}
	}

	private static void replace(Path temp, Path target) throws IOException
	{
		try
		{
			Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		}
		catch (AtomicMoveNotSupportedException e)
		{
			// The temporary file is in the target's folder, so this only happens on unusual file systems.
			Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
