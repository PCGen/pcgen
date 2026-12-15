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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributes;
import java.util.EnumSet;
import java.util.List;

/** Copies save content and checks file attributes exposed by the Java NIO provider. */
final class FileMetadata
{
	private FileMetadata()
	{
	}

	/** Copies to an unused staging path with the metadata supported by the Java NIO provider. */
	static void copy(Path source, Path destination) throws IOException
	{
		Files.copy(source, destination, StandardCopyOption.COPY_ATTRIBUTES);
		copyCreationTime(source, destination);
		verifyAccess(source, destination);
	}

	/** Preserves creation time explicitly because the platform's copy operation may omit it. */
	private static void copyCreationTime(Path source, Path destination) throws IOException
	{
		FileTime creationTime = Files.readAttributes(source, BasicFileAttributes.class).creationTime();
		Files.setAttribute(destination, "basic:creationTime", creationTime);
	}

	/** Removes inherited access grants before staged content is written. */
	static void restrictDirectory(Path directory) throws IOException
	{
		if (SystemUtils.IS_OS_MAC)
		{
			runMacTool("/bin/chmod", "-N", directory.toAbsolutePath().toString());
		}
		else
		{
			AclFileAttributeView view = Files.getFileAttributeView(directory, AclFileAttributeView.class);
			if (view != null)
			{
				List<AclEntry> acl = List.of(AclEntry.newBuilder().setType(AclEntryType.ALLOW)
					.setPrincipal(view.getOwner()).setPermissions(EnumSet.allOf(AclEntryPermission.class))
					.setFlags(AclEntryFlag.DIRECTORY_INHERIT, AclEntryFlag.FILE_INHERIT).build());
				view.setAcl(acl);
				if (!view.getAcl().equals(acl))
				{
					throw new IOException("Could not restrict access to the temporary save directory");
				}
			}
		}
	}

	/** Runs a fixed system utility and waits for its writer to stop before allowing cleanup. */
	private static void runMacTool(String... command) throws IOException
	{
		Process process = new ProcessBuilder(command).redirectErrorStream(true)
			.redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
		try
		{
			int result = process.waitFor();
			if (result != 0)
			{
				throw new IOException("Could not preserve macOS file access rules (exit code " + result + ")");
			}
		}
		catch (InterruptedException e)
		{
			process.destroyForcibly();
			process.onExit().join();
			Thread.currentThread().interrupt();
			throw new IOException("Interrupted while preserving file metadata", e);
		}
	}


	/** Rejects copies whose provider silently omitted ownership or access rules. */
	private static void verifyAccess(Path from, Path to) throws IOException
	{
		// Matching permission bits alone is insufficient: a new owner or group can grant access to different people.
		// COPY_ATTRIBUTES may silently omit ownership or security attributes. Do not publish a weaker replacement.
		if (Files.getFileStore(from).supportsFileAttributeView("owner") && !Files.getOwner(from).equals(Files.getOwner(to)))
		{
			throw new IOException("Could not preserve the save target's owner. Use Save As to create a new file.");
		}
		if (Files.getFileStore(from).supportsFileAttributeView("posix"))
		{
			PosixFileAttributes original = Files.readAttributes(from, PosixFileAttributes.class);
			PosixFileAttributes replacement = Files.readAttributes(to, PosixFileAttributes.class);
			if (!original.group().equals(replacement.group()) || !original.permissions().equals(replacement.permissions()))
			{
				throw new IOException("Could not preserve the save target's group and permissions. "
					+ "Use Save As to create a new file.");
			}
		}
		AclFileAttributeView originalAcl = Files.getFileAttributeView(from, AclFileAttributeView.class);
		if (originalAcl != null
			&& !originalAcl.getAcl().equals(Files.getFileAttributeView(to, AclFileAttributeView.class).getAcl()))
		{
			throw new IOException("Could not preserve the save target's access control list. "
				+ "Use Save As to create a new file.");
		}
	}

}
