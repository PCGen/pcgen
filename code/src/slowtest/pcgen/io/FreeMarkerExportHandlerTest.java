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

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.StringWriter;

import pcgen.AbstractCharacterTestCase;

import org.junit.jupiter.api.Test;

/**
 * Exercises the FreeMarker handler with a published character sheet.
 */
class FreeMarkerExportHandlerTest extends AbstractCharacterTestCase
{
	private static final File TEMPLATE =
		new File("outputsheets/d20/fantasy/htmlxml/csheet_test-html.ftl");

	@Test
	void exportsPublishedSheet() throws Exception
	{
		getCharacter().setName("FreeMarker Hero");
		StringWriter output = new StringWriter();

		try (BufferedWriter writer = new BufferedWriter(output))
		{
			ExportHandler.createExportHandler(TEMPLATE).write(getCharacter(), writer);

			String html = output.toString();
			assertAll(
				() -> assertTrue(html.contains("<p> Character Name: FreeMarker Hero </p>")),
				() -> assertTrue(html.contains("<p> Fighter: 0 </p>")),
				() -> assertTrue(html.contains("<p> Rogue: 0 </p>")),
				() -> assertTrue(html.stripTrailing().endsWith("</html>")));
		}
	}

	@Test
	void propagatesFlushFailure() throws Exception
	{
		IOException failure = new IOException("Output flush failed");
		try (BufferedWriter writer = new BufferedWriter(new StringWriter())
		{
			@Override
			public void flush() throws IOException
			{
				throw failure;
			}
		})
		{
			ExportException exception = assertThrows(ExportException.class,
				() -> ExportHandler.createExportHandler(TEMPLATE).write(getCharacter(), writer));

			assertSame(failure, exception.getCause());
		}
	}
}
