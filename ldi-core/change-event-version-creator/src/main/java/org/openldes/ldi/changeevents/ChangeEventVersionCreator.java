package org.openldes.ldi.changeevents;

import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.apache.jena.irix.IRIException;
import org.apache.jena.irix.IRIx;
import org.apache.jena.rdf.model.*;
import org.apache.jena.vocabulary.DCTerms;
import org.apache.jena.vocabulary.RDF;
import org.openldes.ldi.types.LdiOneToManyTransformer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigInteger;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Folds change events (an object id, its namespace and version id, and a list of changed attributes with their old
 * and new values) into full versions of the changed object. Keeps the current attributes per object in an
 * {@link ObjectStateRepository} and emits one version model per applied event: the version IRI is the only IRI
 * subject, each attribute's class IRI is a predicate on it, and blank-node values are copied with their full
 * description.
 */
public class ChangeEventVersionCreator implements LdiOneToManyTransformer {

	private static final Logger LOGGER = LoggerFactory.getLogger(ChangeEventVersionCreator.class);

	private static final String PROV = "http://www.w3.org/ns/prov#";
	private static final String AS = "https://www.w3.org/ns/activitystreams#";
	private static final Property GENERATED_AT_TIME = ResourceFactory.createProperty(PROV + "generatedAtTime");
	private static final Property WAS_REVISION_OF = ResourceFactory.createProperty(PROV + "wasRevisionOf");
	private static final Property AS_DELETED = ResourceFactory.createProperty(AS + "deleted");
	private static final Resource TOMBSTONE = ResourceFactory.createResource(AS + "Tombstone");
	private static final Resource VALUE_ROOT = ResourceFactory.createResource("urn:ldi:change-event-value");
	/** The longest object IRI that is kept in the state; the same number as the column length of the SQL entity. */
	public static final int MAX_OBJECT_IRI_LENGTH = 1024;
	/** The longest event id and version id that are kept in the state; the same as the SQL entity column lengths. */
	public static final int MAX_ID_LENGTH = 255;
	private static final int LOGGED_LENGTH = 200;

	private static final Pattern NUMERIC = Pattern.compile("\\d+");
	private static final String GEMIST_EVENT = "gemistEvent";
	private static final String INHOUD_CORRECTIE = "inhoudCorrectie";

	private enum Kind {CREATE, UPDATE, DELETE}

	private final Property eventType;
	private final Property eventId;
	private final Property eventTime;
	private final Property objectId;
	private final Property objectNamespace;
	private final Property versionId;
	private final Property attributes;
	private final Property oldValue;
	private final Property newValue;
	private final Property affectsCurrentState;
	private final Property correctionCategory;
	private final Property corrects;
	private final Property correctedVersion;
	private final Property correctedEvent;
	private final Property wrongValue;
	private final Pattern kindPattern;
	private final Pattern correctionPattern;
	private final boolean eventIdInVersionIri;
	private final ObjectStateRepository repository;

	/** A creator with version IRIs that end with the version id. */
	public ChangeEventVersionCreator(ChangeEventPredicates predicates, Pattern kindPattern, Pattern correctionPattern,
	                                 ObjectStateRepository repository) {
		this(predicates, kindPattern, correctionPattern, false, repository);
	}

	/**
	 * @param eventIdInVersionIri whether the version IRI ends with the event id, after the version id. This keeps the
	 *                            versions of a feed that gives several events of an object the same version id apart.
	 */
	public ChangeEventVersionCreator(ChangeEventPredicates predicates, Pattern kindPattern, Pattern correctionPattern,
	                                 boolean eventIdInVersionIri, ObjectStateRepository repository) {
		this.eventType = property(predicates.eventType());
		this.eventId = property(predicates.eventId());
		this.eventTime = property(predicates.eventTime());
		this.objectId = property(predicates.objectId());
		this.objectNamespace = property(predicates.objectNamespace());
		this.versionId = property(predicates.versionId());
		this.attributes = property(predicates.attributes());
		this.oldValue = property(predicates.oldValue());
		this.newValue = property(predicates.newValue());
		this.affectsCurrentState = property(predicates.affectsCurrentState());
		this.correctionCategory = property(predicates.correctionCategory());
		this.corrects = property(predicates.corrects());
		this.correctedVersion = property(predicates.correctedVersion());
		this.correctedEvent = property(predicates.correctedEvent());
		this.wrongValue = property(predicates.wrongValue());
		this.kindPattern = kindPattern;
		this.correctionPattern = correctionPattern;
		this.eventIdInVersionIri = eventIdInVersionIri;
		this.repository = repository;
	}

	private static Property property(String iri) {
		return ResourceFactory.createProperty(Objects.requireNonNull(iri, "predicate IRI"));
	}

	/**
	 * Applies the event and saves the new state at once.
	 *
	 * @return one version model, or an empty list when the event is not applied
	 */
	@Override
	public synchronized List<Model> transform(Model event) {
		Prepared prepared = prepare(event);
		commit(prepared);
		return prepared.versions();
	}

	/**
	 * The result of an event that is not saved yet: the versions to emit and the state to keep once they are accepted.
	 *
	 * @param versions the version models to emit, empty when the event is not applied
	 * @param newState the new state of the object, empty when the event is not applied
	 */
	public record Prepared(List<Model> versions, Optional<ObjectState> newState) {
		public static final Prepared NONE = new Prepared(List.of(), Optional.empty());
	}

	/**
	 * Works out what the event gives, without changing the repository. Call {@link #commit} once the versions are
	 * accepted downstream, so an event that could not be delivered is not skipped as a replay when it comes again.
	 * The caller must not interleave the prepare, the delivery and the commit of one event with another event.
	 */
	public synchronized Prepared prepare(Model event) {
		List<Resource> roots = event.listSubjectsWithProperty(objectId).toList();
		if (roots.isEmpty()) {
			LOGGER.debug("Event without payload: skipped");
			return Prepared.NONE;
		}
		List<Resource> envelopes = event.listSubjectsWithProperty(eventId).toList();
		if (envelopes.size() != 1 || roots.size() != 1) {
			LOGGER.warn("Expected one event and one payload root, found {} and {}: event skipped",
					envelopes.size(), roots.size());
			return Prepared.NONE;
		}
		Resource envelope = envelopes.getFirst();
		Resource root = roots.getFirst();
		String id = lexical(envelope, eventId);
		String type = lexical(envelope, eventType);

		Matcher kindMatcher = type == null ? null : kindPattern.matcher(type);
		if (kindMatcher == null || !kindMatcher.find()) {
			LOGGER.debug("Event {} of unknown kind {}: skipped", id, type);
			return Prepared.NONE;
		}
		String kindName = kindMatcher.group(1);
		boolean correction = correctionPattern.matcher(type).find();
		if (correction && !"true".equals(lexical(root, affectsCurrentState))) {
			LOGGER.debug("Correction {} does not affect the current state: skipped", id);
			return Prepared.NONE;
		}
		Optional<Kind> kind = Arrays.stream(Kind.values()).filter(k -> k.name().equalsIgnoreCase(kindName)).findFirst();
		if (kind.isEmpty()) {
			LOGGER.debug("Event {} of kind {} is not applied: skipped", id, kindName);
			return Prepared.NONE;
		}
		return apply(event, envelope, root, id, kind.get(), correction);
	}

	private Prepared apply(Model event, Resource envelope, Resource root, String id, Kind kind, boolean correction) {
		String objectIri = objectIri(root);
		if (objectIri == null) {
			if (LOGGER.isWarnEnabled()) {
				LOGGER.warn("Event {} has no valid object IRI (namespace {}, id {}): skipped", id,
						lexical(root, objectNamespace), lexical(root, objectId));
			}
			return Prepared.NONE;
		}
		String time = lexical(envelope, eventTime);
		if (id == null || time == null || !XSDDatatype.XSDdateTime.isValid(time)) {
			LOGGER.warn("Event {} on {} has no id or no valid time ({}): skipped", id, objectIri, time);
			return Prepared.NONE;
		}
		Optional<CorrectionDetails> details = correction
				? correctionDetails(root, objectIri, id)
				: Optional.of(CorrectionDetails.NONE);
		if (details.isEmpty()) {
			return Prepared.NONE;
		}
		String payloadVersion = lexical(root, versionId);
		// a correction without a version id takes the event time
		String version = payloadVersion == null && correction ? time : payloadVersion;
		if (version == null) {
			LOGGER.warn("Event {} on {} has no version id: skipped", id, objectIri);
			return Prepared.NONE;
		}
		// the event time can become the version id (see versionSegment), so it is capped like the version id
		if (isTooLong(objectIri, id, version, time)) {
			return Prepared.NONE;
		}
		return applyToState(event, root, new EventRef(objectIri, id, time), kind, details.get(), version);
	}

	/**
	 * The category of a correction, and the version id and event id it corrects.
	 *
	 * @param category   the category name, null when the event is not a correction
	 * @param revisionOf the corrected version id of a content correction, null otherwise
	 * @param eventId    the corrected event id of a content correction, null otherwise or when it is not given
	 */
	private record CorrectionDetails(String category, String revisionOf, String eventId) {
		static final CorrectionDetails NONE = new CorrectionDetails(null, null, null);
	}

	/** The object an event applies to, the event id and the event time. */
	private record EventRef(String objectIri, String eventId, String time) {
	}

	/**
	 * A version to emit.
	 *
	 * @param iri         the version IRI
	 * @param revisionIri the IRI of the corrected version, null when there is none to link to
	 */
	private record NewVersion(EventRef event, String iri, String versionId, String revisionIri, boolean tombstone) {
	}

	/** @return the category and corrected version of the correction, or empty (logged) when it is skipped */
	private Optional<CorrectionDetails> correctionDetails(Resource root, String objectIri, String id) {
		String category = category(root);
		if (category == null) {
			if (LOGGER.isWarnEnabled()) {
				LOGGER.warn("Correction on {} (event {}) has a missing or unknown category {}: skipped", objectIri, id,
						lexical(root, correctionCategory));
			}
			return Optional.empty();
		}
		if (!INHOUD_CORRECTIE.equals(category)) {
			return Optional.of(new CorrectionDetails(category, null, null));
		}
		String revisionOf = corrected(root, correctedVersion);
		if (revisionOf == null) {
			LOGGER.warn("Content correction on {} (event {}) does not name the corrected version: skipped",
					objectIri, id);
			return Optional.empty();
		}
		return Optional.of(new CorrectionDetails(category, revisionOf, corrected(root, correctedEvent)));
	}

	/** Whether an id does not fit in the state (logged). */
	private static boolean isTooLong(String objectIri, String id, String version, String time) {
		if (objectIri.length() > MAX_OBJECT_IRI_LENGTH || id.length() > MAX_ID_LENGTH
				|| version.length() > MAX_ID_LENGTH || time.length() > MAX_ID_LENGTH) {
			if (LOGGER.isWarnEnabled()) {
				LOGGER.warn("Event {} on {} has an object IRI longer than {}, or an event id, version id or event time longer than {}: "
						+ "skipped", abbreviate(id), abbreviate(objectIri), MAX_OBJECT_IRI_LENGTH, MAX_ID_LENGTH);
			}
			return true;
		}
		return false;
	}

	private Prepared applyToState(Model event, Resource root, EventRef ref, Kind kind, CorrectionDetails details,
	                              String version) {
		String objectIri = ref.objectIri();
		String id = ref.eventId();
		Optional<ObjectState> previous = repository.get(objectIri);
		if (previous.isPresent() && !isNewer(id, previous.get().lastEventId())) {
			LOGGER.debug("Event {} on {} is not newer than the last applied event {}: skipped", id, objectIri,
					previous.get().lastEventId());
			return Prepared.NONE;
		}
		if (kind != Kind.CREATE && (previous.isEmpty() || previous.get().deleted())) {
			logMissingObject(kind, previous.isEmpty(), ref);
			return Prepared.NONE;
		}

		if (hasSharedBlankNode(event, root)) {
			LOGGER.warn("Value with a blank node referenced more than once (shared or cyclic) on {} (event {}): "
					+ "skipped", objectIri, id);
			return Prepared.NONE;
		}

		ObjectState last = previous.orElse(null);
		Model state = newState(event, root, kind, last, details.category(), ref);
		// without the event id in the IRI, the version id must be unique per object
		String newVersionId = eventIdInVersionIri ? version : uniqueVersionId(version, details.revisionOf(), last, ref);
		String versionIri = versionIri(objectIri, newVersionId, id);
		if (!isAbsoluteIri(versionIri)) {
			LOGGER.warn("Event {} on {} gives an invalid version IRI {}: skipped", id, objectIri, versionIri);
			return Prepared.NONE;
		}
		String revisionIri = revisionIri(details, ref);
		if (revisionIri != null && !isAbsoluteIri(revisionIri)) {
			LOGGER.warn("Correction {} on {} names an invalid corrected version {}: skipped", id, objectIri,
					details.revisionOf());
			return Prepared.NONE;
		}

		Model output = version(new NewVersion(ref, versionIri, newVersionId, revisionIri, kind == Kind.DELETE), root, state);
		return new Prepared(List.of(output),
				Optional.of(new ObjectState(objectIri, id, newVersionId, kind == Kind.DELETE, state)));
	}

	private String versionIri(String objectIri, String version, String id) {
		String iri = objectIri + "/" + version;
		return eventIdInVersionIri ? iri + "/" + encode(id) : iri;
	}

	/** The IRI of the version that a content correction corrects, null when there is none or it cannot be made. */
	private String revisionIri(CorrectionDetails details, EventRef ref) {
		if (details.revisionOf() == null) {
			return null;
		}
		if (eventIdInVersionIri && details.eventId() == null) {
			LOGGER.warn("Content correction on {} (event {}) does not name the corrected event: no link to the corrected "
					+ "version", ref.objectIri(), ref.eventId());
			return null;
		}
		return versionIri(ref.objectIri(), details.revisionOf(), details.eventId());
	}

	/** Percent-encodes everything but the unreserved characters of an IRI, like ENCODE_FOR_URI in SPARQL. */
	private static String encode(String segment) {
		return URLEncoder.encode(segment, StandardCharsets.UTF_8)
				.replace("+", "%20").replace("*", "%2A").replace("%7E", "~");
	}

	private static void logMissingObject(Kind kind, boolean unknown, EventRef ref) {
		if (LOGGER.isWarnEnabled()) {
			LOGGER.warn("{} on {} object {} (event {}): skipped", kind.name().toLowerCase(),
					unknown ? "unknown" : "deleted", ref.objectIri(), ref.eventId());
		}
	}

	/**
	 * The attributes of the object after the event: none for a delete, the new ones for a create, the previous ones
	 * changed for an update.
	 *
	 * @param previous the last state of the object, null when it is unknown (only for a create)
	 */
	private Model newState(Model event, Resource root, Kind kind, ObjectState previous, String category,
	                       EventRef ref) {
		Model state = ModelFactory.createDefaultModel();
		if (kind == Kind.CREATE) {
			applyAttributes(event, root, state, null, ref.objectIri(), ref.eventId());
		} else if (kind == Kind.UPDATE) {
			state.add(previous.attributes());
			Property expected = INHOUD_CORRECTIE.equals(category) ? wrongValue : oldValue;
			applyAttributes(event, root, state, expected, ref.objectIri(), ref.eventId());
		}
		return state;
	}

	/**
	 * The version id of a version whose IRI ends with it: the version id of the event, or the event time when that id
	 * is already taken.
	 *
	 * @param previous the last state of the object, null when it is unknown
	 */
	private static String uniqueVersionId(String version, String revisionOf, ObjectState previous, EventRef ref) {
		if (version.equals(revisionOf)) {
			LOGGER.info("Version id {} of {} (event {}) is the corrected version id: the version IRI uses the event time {}",
					version, ref.objectIri(), ref.eventId(), ref.time());
			return ref.time();
		}
		if (previous != null && version.equals(previous.versionId())) {
			// safety net: a feed's version id is normally unique per object; only the last version is compared
			LOGGER.warn("Version id {} of {} (event {}) is the id of its last version: the version IRI uses the event time {}",
					version, ref.objectIri(), ref.eventId(), ref.time());
			return ref.time();
		}
		return version;
	}

	/**
	 * Saves the state of a {@link #prepare prepared} event; nothing to do when the event was not applied.
	 */
	public synchronized void commit(Prepared prepared) {
		prepared.newState().ifPresent(repository::save);
	}

	private static String abbreviate(String value) {
		return value.length() <= LOGGED_LENGTH ? value : value.substring(0, LOGGED_LENGTH) + "...";
	}

	private Model version(NewVersion version, Resource root, Model state) {
		String time = version.event().time();
		Model output = ModelFactory.createDefaultModel();
		Resource subject = output.createResource(version.iri());
		subject.addProperty(DCTerms.isVersionOf, output.createResource(version.event().objectIri()));
		subject.addLiteral(GENERATED_AT_TIME, output.createTypedLiteral(time, XSDDatatype.XSDdateTime));
		subject.addProperty(versionId, version.versionId());
		subject.addProperty(objectId, lexical(root, objectId));
		subject.addProperty(eventId, version.event().eventId());
		if (version.revisionIri() != null) {
			subject.addProperty(WAS_REVISION_OF, output.createResource(version.revisionIri()));
		}
		if (version.tombstone()) {
			subject.addProperty(RDF.type, TOMBSTONE);
			subject.addLiteral(AS_DELETED, output.createTypedLiteral(time, XSDDatatype.XSDdateTime));
			return output;
		}
		state.listStatements(ObjectState.PLACEHOLDER, null, (RDFNode) null).forEachRemaining(statement ->
				output.add(subject, statement.getPredicate(), copy(state, statement.getObject(), output)));
		return output;
	}

	/**
	 * Applies the attributes of the event to the state. With an expected-value predicate (an update), each
	 * attribute's expected values are compared with the state first; a difference is logged and the change is
	 * applied anyway.
	 */
	private void applyAttributes(Model event, Resource root, Model state, Property expected, String objectIri,
	                             String id) {
		attributesByClass(event, root, objectIri, id).forEach((attributeClass, nodes) -> {
			if (nodes.size() > 1) {
				LOGGER.warn("Attribute {} of {} (event {}) occurs {} times: not applied", attributeClass, objectIri, id,
						nodes.size());
				return;
			}
			Resource attribute = nodes.getFirst();
			List<RDFNode> current = state.listObjectsOfProperty(ObjectState.PLACEHOLDER, attributeClass).toList();
			if (expected != null) {
				List<RDFNode> expectedValues = event.listObjectsOfProperty(attribute, expected).toList();
				if (!sameValues(event, expectedValues, state, current)) {
					LOGGER.warn("Attribute {} of {} (event {}): {} {} differs from the current value {}; applied anyway",
							attributeClass, objectIri, id, expected.getLocalName(), expectedValues, current);
				}
			}
			for (RDFNode value : current) {
				state.remove(ObjectState.PLACEHOLDER, attributeClass, value);
				removeDescription(state, value);
			}
			for (RDFNode value : event.listObjectsOfProperty(attribute, newValue).toList()) {
				state.add(ObjectState.PLACEHOLDER, attributeClass, copy(event, value, state));
			}
		});
	}

	/** The attributes of the event per class; an attribute without exactly one class is left out (logged). */
	private Map<Property, List<Resource>> attributesByClass(Model event, Resource root, String objectIri, String id) {
		Map<Property, List<Resource>> byClass = new LinkedHashMap<>();
		for (RDFNode node : event.listObjectsOfProperty(root, attributes).toList()) {
			List<Resource> classes = node.isResource()
					? event.listObjectsOfProperty(node.asResource(), RDF.type).filterKeep(RDFNode::isURIResource)
					.mapWith(RDFNode::asResource).toList()
					: List.of();
			if (classes.size() == 1) {
				byClass.computeIfAbsent(event.createProperty(classes.getFirst().getURI()), k -> new ArrayList<>())
						.add(node.asResource());
			} else {
				LOGGER.warn("Attribute of {} (event {}) without exactly one class: not applied", objectIri, id);
			}
		}
		return byClass;
	}

	/**
	 * Copies a value to another model. A blank node is copied as a tree of fresh blank nodes with all its
	 * statements (its concise bounded description). Only for values whose blank nodes form a tree (see
	 * {@link #hasSharedBlankNode}), so every blank node in the copy is referenced once.
	 */
	static RDFNode copy(Model from, RDFNode value, Model to) {
		return copy(from, value, to, to.createResource());
	}

	private static RDFNode copy(Model from, RDFNode value, Model to, Resource target) {
		if (!value.isAnon()) {
			return value;
		}
		for (Statement statement : from.listStatements(value.asResource(), null, (RDFNode) null).toList()) {
			RDFNode object = statement.getObject();
			to.add(target, statement.getPredicate(), object.isAnon() ? copy(from, object, to, to.createResource()) : object);
		}
		return target;
	}

	/**
	 * Whether a blank node reachable from a value of an attribute is the object of more than one statement. Such a
	 * value (shared nodes or a cycle) cannot be published with each blank node referenced once, and copying it as a
	 * tree could grow exponentially. Visits each node once.
	 */
	private boolean hasSharedBlankNode(Model event, Resource root) {
		Set<Resource> visited = new HashSet<>();
		Deque<Resource> pending = new ArrayDeque<>();
		for (RDFNode attribute : event.listObjectsOfProperty(root, attributes).toList()) {
			if (!attribute.isResource()) {
				continue;
			}
			for (Property predicate : List.of(oldValue, newValue, wrongValue)) {
				event.listObjectsOfProperty(attribute.asResource(), predicate).filterKeep(RDFNode::isAnon)
						.forEachRemaining(value -> pending.add(value.asResource()));
			}
		}
		while (!pending.isEmpty()) {
			Resource node = pending.pop();
			if (!visited.add(node)) {
				return true;
			}
			if (event.listStatements(null, null, node).toList().size() > 1) {
				return true;
			}
			event.listObjectsOfProperty(node, null).filterKeep(RDFNode::isAnon)
					.forEachRemaining(object -> pending.push(object.asResource()));
		}
		return false;
	}

	private static void removeDescription(Model model, RDFNode value) {
		if (!value.isAnon()) {
			return;
		}
		Resource node = value.asResource();
		List<Statement> statements = model.listStatements(node, null, (RDFNode) null).toList();
		model.remove(statements);
		statements.forEach(statement -> removeDescription(model, statement.getObject()));
	}

	/** Compares two lists of values as multisets; blank nodes compare by the shape of their description. */
	private static boolean sameValues(Model leftModel, List<RDFNode> left, Model rightModel, List<RDFNode> right) {
		if (left.size() != right.size()) {
			return false;
		}
		List<RDFNode> unmatched = new ArrayList<>(right);
		for (RDFNode value : left) {
			Optional<RDFNode> match = unmatched.stream()
					.filter(candidate -> sameValue(leftModel, value, rightModel, candidate)).findFirst();
			if (match.isEmpty()) {
				return false;
			}
			unmatched.remove(match.get());
		}
		return true;
	}

	private static boolean sameValue(Model leftModel, RDFNode left, Model rightModel, RDFNode right) {
		if (!left.isAnon() || !right.isAnon()) {
			return left.asNode().equals(right.asNode());
		}
		return describe(leftModel, left).isIsomorphicWith(describe(rightModel, right));
	}

	private static Model describe(Model model, RDFNode value) {
		Model description = ModelFactory.createDefaultModel();
		copy(model, value, description, description.createResource(VALUE_ROOT.getURI()));
		return description;
	}

	private String objectIri(Resource root) {
		String namespace = lexical(root, objectNamespace);
		String id = lexical(root, objectId);
		if (namespace == null || id == null || id.isEmpty()) {
			return null;
		}
		String base = namespace.endsWith("/") ? namespace.substring(0, namespace.length() - 1) : namespace;
		String iri = base + "/" + id;
		return isAbsoluteIri(iri) ? iri : null;
	}

	private static boolean isAbsoluteIri(String iri) {
		try {
			return IRIx.create(iri).isAbsolute();
		} catch (IRIException e) {
			return false;
		}
	}

	private String category(Resource root) {
		String category = lexical(root, correctionCategory);
		if (category == null) {
			return null;
		}
		String name = category.substring(Math.max(category.lastIndexOf('#'), category.lastIndexOf('/')) + 1);
		return GEMIST_EVENT.equals(name) || INHOUD_CORRECTIE.equals(name) ? name : null;
	}

	/** The value of a predicate on the node that describes what the correction corrects; null when absent. */
	private String corrected(Resource root, Property predicate) {
		Statement corrected = root.getProperty(corrects);
		return corrected == null || !corrected.getObject().isResource()
				? null
				: lexical(corrected.getResource(), predicate);
	}

	/** The lexical form of a literal, or the IRI of a named node; null when absent. */
	private static String lexical(Resource subject, Property predicate) {
		Statement statement = subject.getProperty(predicate);
		if (statement == null) {
			return null;
		}
		RDFNode object = statement.getObject();
		if (object.isLiteral()) {
			return object.asLiteral().getLexicalForm();
		}
		return object.isURIResource() ? object.asResource().getURI() : null;
	}

	/** Numeric ids compare as numbers; any other id is only "not newer" when it equals the last one. */
	static boolean isNewer(String id, String lastId) {
		if (lastId == null) {
			return true;
		}
		if (NUMERIC.matcher(id).matches() && NUMERIC.matcher(lastId).matches()) {
			return new BigInteger(id).compareTo(new BigInteger(lastId)) > 0;
		}
		return !id.equals(lastId);
	}
}
