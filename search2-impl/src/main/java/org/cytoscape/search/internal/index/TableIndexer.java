package org.cytoscape.search.internal.index;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.apache.lucene.document.BinaryDocValuesField;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.DoublePoint;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.IntPoint;
import org.apache.lucene.document.LongPoint;
import org.apache.lucene.document.StringField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.Term;
import org.apache.lucene.util.BytesRef;
import org.cytoscape.model.CyColumn;
import org.cytoscape.model.CyNetwork;
import org.cytoscape.model.CyRow;
import org.cytoscape.model.CyTable;
import org.cytoscape.model.CyTableUtil;
import org.cytoscape.search.internal.progress.ProgressMonitor;

public class TableIndexer {
	
	private static final String NUMBER_TEXT_PREFIX = "CY_SEARCH2_NUMBER_TEXT:";
	
	
	public static void indexTable(Index index, CyTable table, ProgressMonitor pm) throws IOException {
		var dpm = pm.toDiscrete(table.getRowCount());
		
		CyColumn keyCol = table.getPrimaryKey();
		String keyName = keyCol.getName();
		Class<?> keyType = keyCol.getType();
		
		IndexWriter writer = index.getWriter();
		
		for(CyRow row : table.getAllRows()) {
			var key = row.get(keyName, keyType);
			var doc = createDocument(table, key, index.getTableType());
			if(doc != null) {
				writer.addDocument(doc);
			}
			dpm.increment();
		}
		
		writer.commit();
		
		dpm.done();
	}
	
	
	public static void updateRows(Index index, CyTable table, Collection<? extends Object> keys, ProgressMonitor pm) throws IOException {
		var dpm = pm.toDiscrete(table.getRowCount());

		IndexWriter writer = index.getWriter();
		
		for(var key : keys) {
			var term = new Term(SearchManager.INDEX_FIELD, String.valueOf(key));
			var doc = createDocument(table, key, index.getTableType());
			
			if(doc == null) {
				writer.deleteDocuments(term);
			} else {
				writer.updateDocument(term, doc); // This also handles the case where new rows are added.
			}
			
			dpm.increment();
		}
		
		writer.commit();
		dpm.done();
	}
	
	
	private static Document createDocument(CyTable table, Object key, TableType type) {
		if(!table.rowExists(key))
			return null;
		
		Document doc = new Document();
		String identifier = String.valueOf(key);
		
		doc.add(new StringField(SearchManager.INDEX_FIELD, identifier, Field.Store.YES));
		doc.add(new BinaryDocValuesField(SearchManager.INDEX_FIELD, new BytesRef(identifier))); // fast access to the key of a match
		doc.add(new StringField(SearchManager.TYPE_FIELD, type.name(), Field.Store.YES));
		
		Set<String> attributeNames = CyTableUtil.getColumnNames(table);

		for(String attrName : attributeNames) {
			if(attrName == null)
				continue;
			if(Objects.equals(CyNetwork.SELECTED, attrName))
				continue;
			
			indexField(doc, table, attrName, key);
		}
		return doc;
	}
	
	
	private static void indexField(Document doc, CyTable table, String attrName, Object key) {
		CyColumn column = table.getColumn(attrName);
		Class<?> valueType = column.getType();
		CyRow row = table.getRow(key);
		
		if(valueType == String.class) {
			String attrValue = row.get(attrName, String.class);
			if(attrValue != null) {
				doc.add(new TextField(attrName, attrValue, Field.Store.NO));
			}				
		} else if(valueType == Integer.class) {
			Integer attrValue = row.get(attrName, Integer.class);
			if(attrValue != null) {
				doc.add(new IntPoint(attrName, attrValue));
				indexNumberAsText(doc, attrName, attrValue);
			}
		} else if(valueType == Long.class) {
			Long attrValue = row.get(attrName, Long.class);
			if(attrValue != null) {
				doc.add(new LongPoint(attrName, attrValue));
				// Wildcards are of no use for SUIDs, and every row has one, so save the time
				if(!column.isPrimaryKey()) {
					indexNumberAsText(doc, attrName, attrValue);
				}
			}
		} else if(valueType == Double.class) {	
			Double attrValue = row.get(attrName, Double.class);
			if(attrValue != null) {
				doc.add(new DoublePoint(attrName, attrValue));
				indexNumberAsText(doc, attrName, attrValue);
			}
		} else if(valueType == Boolean.class) {
			Boolean attrValue = row.get(attrName, Boolean.class);
			if(attrValue != null) {
				doc.add(new StringField(attrName, String.valueOf(attrValue), Field.Store.NO));
			}
		} else if(valueType == List.class) {
			List<?> attrValueList = row.get(attrName, List.class);
			if(attrValueList != null) {
				Class<?> listElementType = column.getListElementType();
				for(Object attrValue : attrValueList) {
					if(attrValue != null) {
						if(listElementType == String.class) {
							doc.add(new TextField(attrName, (String)attrValue, Field.Store.NO));
						} else if (listElementType == Integer.class) {
							doc.add(new IntPoint(attrName, (Integer)attrValue));
							indexNumberAsText(doc, attrName, (Number)attrValue);
						} else if (listElementType == Long.class) {
							doc.add(new LongPoint(attrName, (Long)attrValue));
							indexNumberAsText(doc, attrName, (Number)attrValue);
						} else if (listElementType == Double.class) {	
							doc.add(new DoublePoint(attrName, (Double)attrValue));
							indexNumberAsText(doc, attrName, (Number)attrValue);
						} else if (listElementType == Boolean.class) {
							doc.add(new StringField(attrName, String.valueOf(attrValue), Field.Store.NO));
						}
					}
				}
			}
		}
	}
	
	
	/**
	 * Wildcards only work on text, so numbers are also indexed as text, but in a separate field
	 * because a search that doesn't name a column must not start matching numbers.
	 */
	private static void indexNumberAsText(Document doc, String attrName, Number value) {
		String fieldName = getNumberTextField(attrName);
		String text = value.toString().toLowerCase(); // Queries are converted to lower case
		doc.add(new StringField(fieldName, text, Field.Store.NO));
		
		// Very large and small doubles look like 1.5E7, they should also be found as 15000000
		if(text.indexOf('e') >= 0) {
			doc.add(new StringField(fieldName, new BigDecimal(text).toPlainString(), Field.Store.NO));
		}
	}
	
	static String getNumberTextField(String attrName) {
		return NUMBER_TEXT_PREFIX + attrName;
	}

}
