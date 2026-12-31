package org.cytoscape.io.internal.read.gml;

/*
 * #%L
 * Cytoscape IO Impl (io-impl)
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

import java.io.FilterReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StreamTokenizer;
import java.io.Writer;
import java.nio.charset.Charset;
import java.text.ParseException;
import java.util.List;
import java.util.Vector;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


/**
 * The purpose of hte class is to translate gml into an object tree, and print out an object treee
 * into GML
 */
public class GMLParser {
	
	/**
	 * This character begsin and ends a string literal in a GML file
	 */
	static int QUOTE_CHAR = '"';

	/**
	 * String versio of above
	 */
	static String QUOTE_STRING = "\"";

	/**
	 * This regex pattern will match a valid key
	 */
	static Pattern keyPattern = Pattern.compile("\\w+");
	;

	/**
	 * This regex pattern will match a valid integer
	 */
	static Pattern integerPattern = Pattern.compile("(\\+|\\-){0,1}\\d+");
	;

	/**
	 * This regex pattern will match a valid real (double)
	 */
	static Pattern realPattern = Pattern.compile("[+-]?(\\d+(?:\\.\\d*)?|\\.\\d+)([Ee][+-]?\\d+)?");

	/**
	 * Not in the GML specification, but written by igraph (Inf) and NetworkX (+INF, NAN)
	 */
	static Pattern nonFinitePattern = Pattern.compile("[+-]?(inf|nan)", Pattern.CASE_INSENSITIVE);

	/**
	 * Characters that can't be used as they are in a GML string, e.g. &quot; or &#233;
	 */
	private static final Pattern characterReferencePattern = Pattern.compile("&(?:#(\\d{1,7})|(quot|amp|lt|gt|apos));");

	/*
	 * This string opens a list
	 */
	static String LIST_OPEN = "[";

	/**
	 * This string close a list
	 */
	static String LIST_CLOSE = "]";
	StreamTokenizer tokenizer;

	/**
	 * Constructor has to initialize the relevenat
	 * regular expression patterns
	 */
	public GMLParser(StreamTokenizer tokenizer) {
		this.tokenizer = tokenizer;
	}

	/**
	 * Make a stream tokenizer out of the given this file and read in the file
	 */
	public GMLParser(InputStream stream) throws IOException, Exception {
		tokenizer = createTokenizer(stream); 
		tokenizer.nextToken();
	}

	static StreamTokenizer createTokenizer(InputStream stream) {
		StreamTokenizer tokenizer = new StreamTokenizer(
				new FilterNewlineReader(
						new InputStreamReader(stream, Charset.forName("UTF-8").newDecoder())));

		tokenizer.resetSyntax();
		tokenizer.commentChar('#');
		tokenizer.quoteChar('"');
		tokenizer.eolIsSignificant(false);
		/*
		 * Set up the relevant word and whitespace characters
		 */
		tokenizer.wordChars(' ', '!');
		tokenizer.wordChars('$', '~');
		tokenizer.wordChars('\u00A0', '\u00FF');
		tokenizer.whitespaceChars('\u0000', '\u0020');
		return tokenizer;
	}

	/**
	 * Public method to print out a given object tree(list)
	 * using the supplied filewriter
	 */
	public static void printList(List<KeyValue> list, Writer writer) throws IOException {
		printList(list, "", writer);
	}

	/**
	 * Protected recurive helper method to print out an object tree
	 */
	@SuppressWarnings("unchecked")
	protected static void printList(List<KeyValue> list, String indent, Writer writer)
	    throws IOException {
		for (KeyValue keyVal : list) {
			if (keyVal.value instanceof List) {
				//  If the value is a list, print that list recursively
				//  surrounded by the list open and close characters
				writer.write(indent + keyVal.key + "\t");
				writer.write(LIST_OPEN + "\n");
				printList((List<KeyValue>) keyVal.value, indent + "\t", writer);
				writer.write(indent + LIST_CLOSE + "\n");
			} else if (keyVal.value instanceof String) {
				//  Surround a string with the quote characters
				writer.write(indent + keyVal.key + "\t");
				writer.write(QUOTE_STRING + keyVal.value + QUOTE_STRING + "\n");
			} else if (keyVal.value instanceof Double) {
				//  If the double contains a non-number, we will refuse to write
				//  it out because the result will be invalid gml
				Double value = (Double) keyVal.value;

				if (!(value.isNaN() || value.isInfinite())) {
					writer.write(indent + keyVal.key + "\t");
					writer.write(keyVal.value + "\n");
				}
			} else if (keyVal.value instanceof Integer) {
				//  Everything else (Integer, double) relies upon the default
				//  toString() method  of the object
				writer.write(indent + keyVal.key + "\t");
				writer.write(keyVal.value + "\n");
			}
		}
	}

	/**
	 * A list consists of zero or more paris of keys and values
	 */
	public Vector<KeyValue> parseList() throws IOException, ParseException {
		Vector<KeyValue> result = new Vector<KeyValue>();

		while (isKey()) {
			String key = parseKey();

			if (key == null) {
				throw new ParseException("Bad key", tokenizer.lineno());
			}

			tokenizer.nextToken();

			Object value = parseValue();

			if (value == null) {
				throw new ParseException("Bad value associated with key " + key, tokenizer.lineno());
			}

			result.add(new KeyValue(key, value));
			tokenizer.nextToken();
		}

		return result;
	}

	/**
	 * A key consists of one or more occurrences of lower/upper-case[A-Z][0-9]
	 */
	private boolean isKey() {
		/*
		 * A key must be some kind of wrod
		 */
		if (tokenizer.ttype != StreamTokenizer.TT_WORD) {
			return false;
		}

		return keyPattern.matcher(tokenizer.sval).matches();
	}

	/**
	 * An integer consists of hte characters [0-9]
	 * Assuming hte precondition that we have already checked
	 * for the end of file
	 */
	private boolean isInteger() {
		return integerPattern.matcher(tokenizer.sval).matches();
	}

	/**
	 * A real consists of digits with an optional decimal point and an optional exponent.
	 * Assuming the preconiditon that we have already checked for hte end of file
	 */
	private boolean isReal() {
		return realPattern.matcher(tokenizer.sval).matches() || nonFinitePattern.matcher(tokenizer.sval).matches();
	}

	/**
	 * A string consits of a string that begins and ends with the quote character
	 * The streamtokenizer will basically check for this for me, so I just
	 * have to check the token type and see if it is a quote char
	 * It's also not supposed ot have a couple things in it, but I don't really
	 * have a check for that.
	 */
	private boolean isString() {
		return tokenizer.ttype == QUOTE_CHAR;
	}

	/**
	 * A list starts with the list open character
	 * I'm assuming I get some white space before and
	 * after the list delimiter, that might not actually
	 * be true according to the spec
	 */
	private boolean isList() {
		return tokenizer.sval.equals(LIST_OPEN);
	}

	/**
	 * Verify that the current value is a key,
	 * and then return the key that is found
	 */
	private String parseKey() {
		if (isKey()) {
			return tokenizer.sval;
		} else {
			return null;
		}
	}

	/**
	 * Parse out a value, it can be a integer,real,string, or a list. Assume is has already been found
	 * to not be the end of file
	 */
	private Object parseValue() throws IOException, ParseException {
		Object result = null;

		if (tokenizer.ttype == StreamTokenizer.TT_EOL) {
			return result;
		}

		if (isString()) {
			return decodeCharacterReferences(tokenizer.sval);
		}

		if (isInteger()) {
			return parseInteger(tokenizer.sval);
		}

		if (isReal()) {
			return parseReal(tokenizer.sval);
		}

		if (isList()) {
			tokenizer.nextToken();

			List<KeyValue> list = parseList();

			if (!tokenizer.sval.equals(LIST_CLOSE)) {
				throw new ParseException("Unterminated list", tokenizer.lineno());
			}

			return list;
		}

		return result;
	}

	/**
	 * Returns an Integer or a Long. A number that does not fit in a Long is returned as text, to keep all its digits.
	 */
	private static Object parseInteger(String text) {
		try {
			return Integer.valueOf(text);
		} catch (NumberFormatException e) {
			try {
				return Long.valueOf(text);
			} catch (NumberFormatException e2) {
				return text;
			}
		}
	}

	private static Double parseReal(String text) {
		if (nonFinitePattern.matcher(text).matches()) {
			if (text.toLowerCase().endsWith("nan"))
				return Double.NaN;

			return text.startsWith("-") ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
		}

		return Double.valueOf(text);
	}

	private static String decodeCharacterReferences(String text) {
		if (text == null || text.indexOf('&') < 0)
			return text;

		return characterReferencePattern.matcher(text).replaceAll(match -> {
			String decoded = match.group();

			if (match.group(1) != null) {
				int codePoint = Integer.parseInt(match.group(1));

				if (Character.isValidCodePoint(codePoint))
					decoded = Character.toString(codePoint);
			} else {
				switch (match.group(2)) {
					case "quot": decoded = "\""; break;
					case "amp":  decoded = "&";  break;
					case "lt":   decoded = "<";  break;
					case "gt":   decoded = ">";  break;
					case "apos": decoded = "'";  break;
				}
			}

			return Matcher.quoteReplacement(decoded);
		});
	}

	/**
	 * This misery exists to overcome a bug in the java.io.StreamTokenizer lib.
	 * the problem is that StreamTokenizer treats newlines as end-of-token,
	 * which means you can't have quoted strings over multiple lines.  This,
	 * however, violates the GML grammar.  So, since the grammar treats newlines
	 * and spaces the same outside of comments, we turn all newlines and carriage returns,
	 * except for those terminating comments, into spaces.  Fortunately for us, 
	 * StreamTokenizer only calls the read() method.
	 */
	private static class FilterNewlineReader extends FilterReader {
		boolean inComment = false;
		boolean inQuote = false;
		int inListOpen = 0;
		int inListClose = 0;
		
		public FilterNewlineReader(Reader r) {
			super(r);
		}

		@Override
		public int read() throws IOException {

			// We do this to make sure that we see the open and close lists as tokens
			if (inListOpen == 1) {
				inListOpen = 2;
				return '[';  
			} else if (inListClose == 1) {
				inListClose = 2;
				return ']';
			} else if (inListOpen == 2) {
				inListOpen = 0;
				return ' ';
			} else if (inListClose == 2) {
				inListClose = 0;
				return ' ';
			}

			int c = super.read();

			// Surround [ and ] by spaces
			if ((c == '[') && !inQuote && !inComment) {
				inListOpen = 1;
				return ' ';  // Force a whitespace
			} else if ((c == ']') && !inQuote && !inComment) {
				inListClose = 1;
				return ' ';  // Force a whitespace
			} else if ((c == '\n') || (c == '\r')) {
				if(inComment == true) { // end of comment
					inComment = false;
				}
				else {
					return ' '; // whitespace
				}
			}
			else if (c == '#' && !inQuote) // starting a comment
				inComment = true;
			else if (c == '"' && !inComment) // toggle quote
				inQuote = !inQuote;

			return c;
		}
	}
}
