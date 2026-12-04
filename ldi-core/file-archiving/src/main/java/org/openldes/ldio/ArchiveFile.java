package org.openldes.ldio;

import org.openldes.ldi.timestampextractor.TimestampExtractor;
import org.apache.jena.query.Dataset;
import org.apache.jena.rdf.model.Model;
import org.openldes.ldi.types.DatasetBridge;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;

public class ArchiveFile {

	private final FileName fileName;
	private final ArchiveDirectory archiveDirectory;

	public ArchiveFile(FileName fileName, ArchiveDirectory archiveDirectory) {
		this.fileName = fileName;
		this.archiveDirectory = archiveDirectory;
	}

	/**
	 * Creates a new ArchiveFile
	 *
	 * @param model
	 *            to be archived
	 * @param timestampExtractor
	 *            extractor to obtain timestamp from model
	 * @param archiveRootDir
	 *            root directory of archive
	 * @return new instance of ArchiveFile
	 */
	public static ArchiveFile from(Model model, TimestampExtractor timestampExtractor, String archiveRootDir) {
		LocalDateTime timestamp = timestampExtractor.extractTimestamp(model);
		ArchiveDirectory directory = new ArchiveDirectory(archiveRootDir, timestamp);
		return new ArchiveFile(new FileName(timestamp, directory), directory);
	}

	/**
	 * Creates a new ArchiveFile for a member that holds named graphs, to be written as TriG
	 *
	 * @param dataset
	 *            to be archived; its timestamp can be stated in any of its graphs
	 * @param timestampExtractor
	 *            extractor to obtain timestamp from the dataset
	 * @param archiveRootDir
	 *            root directory of archive
	 * @return new instance of ArchiveFile, with a <code>.trig</code> file extension
	 */
	public static ArchiveFile fromDataset(Dataset dataset, TimestampExtractor timestampExtractor, String archiveRootDir) {
		LocalDateTime timestamp = timestampExtractor.extractTimestamp(DatasetBridge.readOnlyUnion(dataset));
		ArchiveDirectory directory = new ArchiveDirectory(archiveRootDir, timestamp);
		return new ArchiveFile(new FileName(timestamp, directory, FileName.DATASET_FILE_EXTENSION), directory);
	}

	/**
	 * Returns the path of the archive file based on the timestamp property of the
	 * model
	 *
	 * @return the full path of the archive file
	 *         <p>
	 *         example:
	 *         my-archive/2023/11/21/2023-11-21-05-05-00-000000000-2.nq
	 *         </p>
	 */
	public String getFilePath() {
		return fileName.getFilePath();
	}

	public Path getDirectoryPath() {
		return Paths.get(archiveDirectory.getDirectory());
	}

}
