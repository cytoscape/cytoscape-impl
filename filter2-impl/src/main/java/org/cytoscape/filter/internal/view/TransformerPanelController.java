package org.cytoscape.filter.internal.view;

import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;

import javax.swing.ComboBoxModel;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

import org.cytoscape.filter.TransformerManager;
import org.cytoscape.filter.internal.FilterIO;
import org.cytoscape.filter.internal.ModelUtil;
import org.cytoscape.filter.internal.filters.composite.CompositeFilterController;
import org.cytoscape.filter.internal.filters.composite.CompositeFilterPanel;
import org.cytoscape.filter.internal.filters.composite.CompositeSeparator;
import org.cytoscape.filter.internal.filters.composite.CompositeTransformerPanel;
import org.cytoscape.filter.internal.view.TransformerViewManager.TransformerViewElement;
import org.cytoscape.filter.internal.view.look.FilterPanelStyle;
import org.cytoscape.filter.internal.work.TransformerWorker;
import org.cytoscape.filter.internal.work.ValidationManager;
import org.cytoscape.filter.model.CompositeFilter;
import org.cytoscape.filter.model.Filter;
import org.cytoscape.filter.model.NamedTransformer;
import org.cytoscape.filter.model.SubFilterTransformer;
import org.cytoscape.filter.model.Transformer;
import org.cytoscape.model.CyIdentifiable;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.service.util.CyServiceRegistrar;

/*
 * #%L
 * Cytoscape Filters 2 Impl (filter2-impl)
 * $Id:$
 * $HeadURL:$
 * %%
 * Copyright (C) 2006 - 2026 The Cytoscape Consortium
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as 
 * published by the Free Software Foundation, either version 2.1 of the 
 * License, or (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Lesser Public License for more details.
 * 
 * You should have received a copy of the GNU General Lesser Public 
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/lgpl-2.1.html>.
 * #L%
 */

public class TransformerPanelController extends AbstractPanelController<TransformerElement, TransformerPanel> {
	
	private TransformerManager transformerManager;
	private TransformerViewManager transformerViewManager;
	private DynamicComboBoxModel<FilterElement> startWithComboBoxModel;
	
	public TransformerPanelController(
			TransformerManager transformerManager, 
			TransformerViewManager transformerViewManager,
			ValidationManager validationManager,
			FilterPanelController filterPanelController, 
			TransformerWorker worker, 
			FilterIO filterIo, 
			FilterPanelStyle style, 
			final CyServiceRegistrar serviceRegistrar) 
	{
		super(worker, transformerManager, transformerViewManager, validationManager, filterIo, style, serviceRegistrar);
		worker.setController(this);
		
		this.transformerManager = transformerManager;
		this.transformerViewManager = transformerViewManager;

		List<FilterElement> items = new ArrayList<FilterElement>();
		items.add(new FilterElement("Current Selection", null));
		startWithComboBoxModel = new DynamicComboBoxModel<FilterElement>(items);
		filterPanelController.addNamedElementListener(new NamedElementListener<FilterElement>() {
			@Override
			public void handleElementRemoved(FilterElement element) {
				startWithComboBoxModel.remove(element);
			}
			
			@Override
			public void handleElementAdded(FilterElement element) {
				if (element.getFilter() == null) {
					return;
				}
				startWithComboBoxModel.add(element);
			}
		});
		
		addNewElement("Default chain");
	}
	
	@Override
	protected void handleElementSelected(TransformerElement selected, TransformerPanel panel) {
		CompositeTransformerPanel root = new CompositeTransformerPanel(panel, this, selected.getChain(),
				serviceRegistrar);
		panel.setRootPanel(root);
	}

	@Override
	protected void synchronize(TransformerPanel panel) {
	}

	@Override
	protected TransformerElement createElement(String name) {
		ArrayList<Transformer<CyNetwork, CyIdentifiable>> chain = new ArrayList<>();
		return new TransformerElement(name, chain);
	}

	@Override
	protected String getPrompt() {
		return "Please provide a name for your filter chain.";
	}

	@Override
	protected String getCreateElementTitle() {
		return "Create New Filter Chain";
	}

	@Override
	protected String getRenameElementTitle() {
		return "Rename Filter Chain";
	}

	@Override
	protected String getElementTemplate() {
		return "My chain %1$d";
	}

	@Override
	protected String getElementExistsWarningTemplate() {
		return "The name '%1$s' is already being used by another filter chain.  Please provide a different name.";
	}

	@Override
	protected String getCreateMenuLabel() {
		return "New filter chain";
	}
	
	@Override
	protected String getDeleteMenuLabel() {
		return "Remove current filter chain";
	}
	
	@Override
	protected String getRenameMenuLabel() {
		return "Rename current filter chain";
	}
	
	@Override
	protected String getCopyMenuLabel() {
		return "Copy current filter chain";
	}
	
	@Override
	protected String getExportLabel() {
		return "Export filter chains...";
	}
	
	@Override
	protected String getImportLabel() {
		return "Import filter chains...";
	}
	
	@Override
	public String getHandleToolTip() {
		return "Drag this chain entry to reorder.";
	}
	
	public JPopupMenu createAddChainEntryMenu(final CompositeTransformerPanel panel, final TransformerPanel transformerPanel) {
		JPopupMenu menu = new JPopupMenu();
		
		for (final TransformerViewElement element : transformerViewManager.getChainTransformerViewElements()) {
			JMenuItem mi = new JMenuItem(element.toString());
			mi.addActionListener(new ActionListener() {
				@Override
				public void actionPerformed(ActionEvent e) {
					handleAddTransformer(element, panel, transformerPanel);
				}
			});
			menu.add(mi);
		}
		
		return menu;
	}
	
	public ComboBoxModel getStartWithComboBoxModel() {
		return startWithComboBoxModel;
	}

	/** The name of the filter chains start with, or null for the current selection */
	public String getStartWithFilterName() {
		FilterElement selected = startWithComboBoxModel.getSelectedItem();
		return selected == null || selected.getFilter() == null ? null : selected.name;
	}

	/**
	 * Start chains with the named filter, or with the current selection if name is null
	 * or no filter has that name.  Call on the EDT.
	 */
	public void setStartWithFilterName(String name) {
		FilterElement match = null;
		for (FilterElement element : startWithComboBoxModel) {
			if (match == null && element.getFilter() == null)
				match = element;  // "Current Selection"
			if (name != null && element.getFilter() != null && name.equals(element.name)) {
				match = element;
				break;
			}
		}
		startWithComboBoxModel.setSelectedItem(match);
	}

	private void handleAddTransformer(TransformerViewElement element, CompositeTransformerPanel panel, TransformerPanel transformerPanel) {
		Transformer<CyNetwork, CyIdentifiable> transformer = transformerManager.createTransformer(element.getId());
		panel.addTransformer(transformer);
		panel.updateLayout();
	}

	@Override
	public JComponent createView(TransformerPanel parent, Transformer<CyNetwork, CyIdentifiable> transformer, int depth) {
		// CompositeFilterImpl needs a CompositeFilterPanel but the top is blank so view will be null
		JComponent view = transformerViewManager.createView(transformer);
		
		if(transformer instanceof SubFilterTransformer || transformer instanceof CompositeFilter) {
			String addButtonTT = transformerViewManager.getAddButtonTooltip(transformer);
			CompositeFilterController controller = CompositeFilterController.createFor(view, addButtonTT);
			CompositeFilter<CyNetwork,CyIdentifiable> compositeFilter;
			
			if(transformer instanceof SubFilterTransformer)
				compositeFilter = ((SubFilterTransformer<CyNetwork, CyIdentifiable>) transformer).getCompositeFilter();
			else
				compositeFilter = (CompositeFilter<CyNetwork,CyIdentifiable>) transformer;
			
			return new CompositeFilterPanel<TransformerPanel>(parent, this, controller, compositeFilter, depth);
		}
		
		if(view == null)
			throw new IllegalArgumentException("view could not be created for: " + transformer.getId());
		return view;
	}

	public void handleApply(TransformerPanel transformerPanel) {
		worker.requestWork();
	}

	public List<Transformer<CyNetwork, CyIdentifiable>> getTransformers(TransformerPanel panel) {
		CompositeTransformerPanel root = panel.getRootPanel();
		return root.getModel();
	}
	
	@Override
	public void addNamedTransformer(TransformerPanel panel, NamedTransformer<CyNetwork, CyIdentifiable> namedTransformer, boolean strictName) {
		if (!SwingUtilities.isEventDispatchThread()) {
			try {
				SwingUtilities.invokeAndWait(() -> addNamedTransformer(panel, namedTransformer, strictName));
			} catch (InterruptedException e) {
				logger.error("An unexpected error occurred", e);
			} catch (InvocationTargetException e) {
				logger.error("An unexpected error occurred", e);
			}
			return;
		}
		
		int validated = 0;
		for (Transformer<CyNetwork, CyIdentifiable> transformer : namedTransformer.getTransformers()) {
			if (!(transformer instanceof Filter)) {
				validated++;
			}
		}
		if (validated == 0) {
			return;
		}
		
		String name;
		if(strictName)
			name = namedTransformer.getName();
		else
			name = findUniqueName(namedTransformer.getName());
		
		if(getElementByName(name) != null)
			throw new IllegalArgumentException("Transformer with name '" + name + "' already exists.");
		
		TransformerElement element = addNewElement(name);
		for (Transformer<CyNetwork, CyIdentifiable> transformer: namedTransformer.getTransformers()) {
			if (transformer instanceof Filter) {
				continue;
			}
			element.getChain().add(transformer);
		}
		
		TransformerElement selected = (TransformerElement) namedElementComboBoxModel.getSelectedItem();
		if (selected == null) {
			return;
		}
		handleElementSelected(selected, panel);
	}
	
	@SuppressWarnings("unchecked")
	@Override
	public NamedTransformer<CyNetwork, CyIdentifiable>[] getNamedTransformers() {
		DynamicComboBoxModel<TransformerElement> model = getElementComboBoxModel();
		
		NamedTransformer<CyNetwork, CyIdentifiable>[] namedTransformers = new NamedTransformer[model.getSize()];
		int i = 0;
		for (TransformerElement element : model) {
			if (element.getChain() == null) {
				continue;
			}
			namedTransformers[i] = toNamedController(element);
			i++;
		}
		return namedTransformers;
	}
	
	@SuppressWarnings("unchecked")
	private NamedTransformer<CyNetwork, CyIdentifiable> toNamedController(TransformerElement element) {
		Transformer<CyNetwork, CyIdentifiable>[] transformers = element.getChain().toArray(new Transformer[element.getChain().size()]);
		return (NamedTransformer<CyNetwork, CyIdentifiable>) ModelUtil.createNamedTransformer(element.name, transformers);
	}
	
	@Override
	public NamedTransformer<CyNetwork, CyIdentifiable> getSelectedNamedTransformer() {
		DynamicComboBoxModel<TransformerElement> model = getElementComboBoxModel();
		return toNamedController(model.getSelectedItem());
	}
	
	@Override
	public void unregisterView(JComponent elementView) {
	}
	
	
	@Override
	public boolean supportsDrop(TransformerPanel parent, List<Integer> sourcePath, JComponent source, List<Integer> targetPath, JComponent target) {
		if(!super.supportsDrop(parent, sourcePath, source, targetPath, target))
			return false;
		
		boolean sourceIsFilter = sourcePath.size() > 1;
		boolean targetIsFilter = targetPath.size() > 1 || target instanceof CompositeFilterPanel;
		
		if(sourceIsFilter && targetIsFilter)
			return true; // create CompositeFilter or move filters
		if(!sourceIsFilter && !targetIsFilter)
			return true; // reorder top level transformers
		
		return false;
	}
	
	@Override
	public void handleDrop(TransformerPanel parent, JComponent source, List<Integer> sourcePath, JComponent target, List<Integer> targetPath) {
		CompositeTransformerPanel root = parent.getRootPanel();
		try {
			if(sourcePath.size() == 1 && targetPath.size() == 1) {
				int sourceIndex = sourcePath.get(0);
				
				List<Transformer<CyNetwork, CyIdentifiable>> model = root.getModel();
				Transformer<CyNetwork, CyIdentifiable> transformer = model.remove(sourceIndex);
				
				int targetIndex = targetPath.get(targetPath.size() - 1) + 1;
				if (sourceIndex < targetIndex) {
					targetIndex--;
				}
				model.add(targetIndex, transformer);
			}
			else {
				super.handleFilterDrop(parent, source, sourcePath, target, targetPath);
			}
		} catch(Exception e) {
			e.printStackTrace();
		} finally {
			root.updateLayout();
		}
	}
	
	@Override
	public boolean isDropMove(TransformerPanel view, JComponent source, List<Integer> sourcePath, JComponent target, List<Integer> targetPath) {
		if(sourcePath.size() == 1 && targetPath.size() == 1)
			return true;
		
		return target instanceof CompositeSeparator || target instanceof CompositeFilterPanel;
	}
}
