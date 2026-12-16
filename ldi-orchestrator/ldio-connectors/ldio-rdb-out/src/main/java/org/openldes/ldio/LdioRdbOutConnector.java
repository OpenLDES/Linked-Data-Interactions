package org.openldes.ldio;

import static org.openldes.ldio.LdioRdbOut.NAME;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.openldes.ldi.types.LdiComponent;
import org.openldes.ldio.connector.ConnectorType;
import org.openldes.ldio.connector.LdioConnector;
import org.openldes.ldio.connector.LdioProperty;
import org.openldes.ldio.connector.PropertyType;
import org.openldes.ldio.converter.ValueConverter;
import org.openldes.ldio.pipeline.creation.LdioOutputConfigurator;
import org.openldes.ldio.pipeline.creation.valueobjects.ComponentProperties;
import org.openldes.ldio.repository.DbRepository;
import org.openldes.ldio.repository.StatementCreationService;
import org.openldes.ldio.sparqlselect.SparqlSelectService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@LdioConnector(
    name = NAME,
    type = ConnectorType.OUTPUT,
    description = "Inserts the results of a SPARQL SELECT query on every model as rows in a relational database table. The database is the Spring Boot datasource (spring.datasource.*).",
    properties = {
        @LdioProperty(name = LdioRdbOutConnector.PROPERTY_TABLE_NAME, required = true,
            description = "The name of the database table where the data will be stored",
            example = "sensor"),
        @LdioProperty(name = LdioRdbOutConnector.PROPERTY_SPARQL_SELECT_QUERY, required = true,
            description = "A SPARQL SELECT query to format the members into a tabular format. Its variable names are mapped to the column names",
            example = "SELECT ?id ?name WHERE { ?id <http://schema.org/name> ?name }",
            supportedValues = "SPARQL SELECT query"),
        @LdioProperty(name = LdioRdbOutConnector.PROPERTY_IGNORE_DUPLICATE_KEY_EXCEPTION, type = PropertyType.BOOLEAN,
            description = "Continue with the next member on a duplicate key constraint exception instead of halting the pipeline. Only supported for PostgreSQL",
            defaultValue = "false",
            example = "true")
    })
public class LdioRdbOutConnector implements LdioOutputConfigurator {

  public static final String PROPERTY_TABLE_NAME = "table-name";
  public static final String PROPERTY_SPARQL_SELECT_QUERY = "sparql-select-query";
  public static final String PROPERTY_IGNORE_DUPLICATE_KEY_EXCEPTION = "ignore-duplicate-key-exception";
  private final Log logger = LogFactory.getLog(getClass());
  private final JdbcTemplate jdbcTemplate;
  private final TransactionTemplate transactionTemplate;

  public LdioRdbOutConnector(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate) {
    this.jdbcTemplate = jdbcTemplate;
    this.transactionTemplate = transactionTemplate;
  }

  @Override
  public LdiComponent configure(ComponentProperties properties) {
    if (properties.getProperty(PROPERTY_TABLE_NAME) == null
        || properties.getProperty(PROPERTY_SPARQL_SELECT_QUERY) == null) {
      throw new IllegalArgumentException(
          "The configuration for '%s' and '%s' is missing".formatted(PROPERTY_TABLE_NAME,
              PROPERTY_SPARQL_SELECT_QUERY));
    }

    // SPARQL Select Service
    ValueConverter valueConverter = new ValueConverter();
    SparqlSelectService sparqlSelectService = new SparqlSelectService(valueConverter);
    // DB Repository
    String tableName = properties.getProperty(PROPERTY_TABLE_NAME);
    String sparqlSelectQuery = properties.getProperty(PROPERTY_SPARQL_SELECT_QUERY);
    Boolean ignoreDuplicateKeyException = properties.getOptionalBoolean(
        PROPERTY_IGNORE_DUPLICATE_KEY_EXCEPTION).orElse(false);
    StatementCreationService statementCreationService = new StatementCreationService();
    DbRepository dbRepository = new DbRepository(jdbcTemplate, transactionTemplate, statementCreationService,
        tableName, ignoreDuplicateKeyException);
    LdioRdbOut ldioRdbOut = new LdioRdbOut(properties, dbRepository, sparqlSelectService,
        tableName, sparqlSelectQuery, ignoreDuplicateKeyException);
    logger.debug("Created LdioRdbOut: " + ldioRdbOut);
    return ldioRdbOut;
  }
}
