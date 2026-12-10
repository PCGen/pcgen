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
package pcgen.cdom.base;

import pcgen.base.proxy.ReadOnly;

/**
 * Exposes an object's concrete class to interface tokens, which receive a staging proxy
 * where {@code instanceof} sees only the interface (CODE-3299).
 */
public interface ConcreteClassProvider
{
	/**
	 * Returns the class of the underlying object, even when called through a proxy.
	 *
	 * @return the concrete class of the underlying object
	 */
	@ReadOnly
	default Class<?> getConcreteClass()
	{
		return getClass();
	}
}
