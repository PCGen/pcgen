/*
 * Copyright 2019 (C) Eitan Adler <lists@eitanadler.com>
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 2.1 of the License, or (at your option) any later version.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.     See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA
 */
package pcgen.gui3.dialog;

import java.io.IOException;
import java.io.UncheckedIOException;

import pcgen.cdom.base.Constants;
import pcgen.system.LanguageBundle;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.stage.Modality;
import javafx.stage.Window;

/**
 * Asks for the name and points of a new purchase method. The FXML holds only the form;
 * this dialog supplies OK and Cancel, keeps itself open on OK until a name is entered,
 * and returns the entered method, or no result on Cancel.
 */
public final class NewPurchaseMethodDialog extends Dialog<NewPurchaseMethodDialog.Result>
{
	/**
	 * The method entered by the user.
	 *
	 * @param name the trimmed, non-blank method name
	 * @param points the points the method grants
	 */
	public record Result(String name, int points)
	{
	}

	@FXML
	private TextField nameEdit;
	@FXML
	private Spinner<Integer> pointsEdit;

	/**
	 * Builds the dialog, modal to its owner. Must be called on the JavaFX thread.
	 *
	 * @param owner the window the dialog belongs to
	 */
	public NewPurchaseMethodDialog(Window owner)
	{
		setTitle(LanguageBundle.getString("in_Prefs_newPurchaseMethodTitle")); //$NON-NLS-1$
		initOwner(owner);
		initModality(Modality.WINDOW_MODAL);
		setResizable(false);

		FXMLLoader loader = new FXMLLoader(
				NewPurchaseMethodDialog.class.getResource("NewPurchaseMethodDialog.fxml"),
				LanguageBundle.getBundle());
		loader.setRoot(getDialogPane());
		loader.setController(this);
		try
		{
			loader.load();
		}
		catch (IOException e)
		{
			throw new UncheckedIOException(e);
		}

		getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
		getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, this::validateBeforeOk);
		setResultConverter(button -> button == ButtonType.OK
				? new Result(enteredName(), pointsEdit.getValue())
				: null);
	}

	/** Reports a blank name and consumes the OK action so the dialog stays open. */
	private void validateBeforeOk(ActionEvent event)
	{
		if (!enteredName().isEmpty())
		{
			return;
		}
		event.consume();
		Alert alert = new Alert(Alert.AlertType.ERROR);
		alert.setTitle(Constants.APPLICATION_NAME);
		alert.setContentText(LanguageBundle.getString("in_Prefs_purchaseMethodNameRequired")); //$NON-NLS-1$
		alert.initOwner(getDialogPane().getScene().getWindow());
		alert.showAndWait();
	}

	private String enteredName()
	{
		return nameEdit.getText().trim();
	}
}
