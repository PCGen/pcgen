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
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.EnumSet;
import java.util.List;

import pcgen.util.Logging;

/** Owns staged save content in a directory with Java NIO access restrictions on the destination filesystem. */
final class TemporarySaveFile implements AutoCloseable
{
	private final Path directory;
	private final Path file;
	private boolean committed;

	private TemporarySaveFile(Path directory)
	{
		this.directory = directory;
		file = directory.resolve("content.tmp");
	}

	/** Requests owner-only directory access through the attribute views supported by Java NIO. */
	static TemporarySaveFile create(Path parent) throws IOException
	{
		FileAttribute<?> access;
		if (Files.getFileStore(parent).supportsFileAttributeView("posix"))
		{
			access = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"));
		}
		else if (Files.getFileStore(parent).supportsFileAttributeView("acl"))
		{
			var owner = parent.getFileSystem().getUserPrincipalLookupService()
				.lookupPrincipalByName(System.getProperty("user.name"));
			List<AclEntry> acl = List.of(AclEntry.newBuilder().setType(AclEntryType.ALLOW)
				.setPrincipal(owner).setPermissions(EnumSet.allOf(AclEntryPermission.class))
				.setFlags(AclEntryFlag.DIRECTORY_INHERIT, AclEntryFlag.FILE_INHERIT).build());
			access = new FileAttribute<List<AclEntry>>()
			{
				@Override
				public String name()
				{
					return "acl:acl";
				}

				@Override
				public List<AclEntry> value()
				{
					return acl;
				}
			};
		}
		else
		{
			throw new IOException("The destination filesystem cannot restrict access to temporary save files");
		}
		TemporarySaveFile stage = new TemporarySaveFile(Files.createTempDirectory(parent, ".pcgen-save-", access));
		try
		{
			stage.restrictDirectory();
			return stage;
		}
		catch (IOException | RuntimeException | Error e)
		{
			try
			{
				stage.close();
			}
			catch (IOException | RuntimeException cleanupFailure)
			{
				e.addSuppressed(cleanupFailure);
			}
			throw e;
		}
	}

	/** Restricts the staging directory's ACL where Java NIO exposes it. */
	private void restrictDirectory() throws IOException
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

	Path file()
	{
		return file;
	}

	/** Records replacement so a later cleanup failure cannot turn a committed save into a failure. */
	void committed()
	{
		committed = true;
	}

	@Override
	public void close() throws IOException
	{
		try
		{
			Files.deleteIfExists(file);
			Files.delete(directory);
		}
		catch (IOException | RuntimeException e)
		{
			if (!committed)
			{
				throw e;
			}
			Logging.log(Logging.WARNING, "Saved the file but could not remove its temporary directory", e);
		}
	}
}
