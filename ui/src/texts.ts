import type { SubsystemLanguage } from '@rbe/orgme-contract'

export type Language = SubsystemLanguage

/** Every visible text of the page, one object per language. */
export type Texts = {
  /** How this language writes a date and a number. */
  locale: string
  title: string
  language: string
  loading: string
  empty: string
  uploadLabel: string
  uploadButton: string
  uploading: string
  tooLarge: string
  uploadFailed: string
  listCaption: string
  colName: string
  colSize: string
  colModified: string
  colActions: string
  download: string
  check: string
  checking: string
  valid: string
  invalid: string
  report: string
  checkFailed: string
  genericError: string
  reload: string
  fileCount: (count: number) => string
}

export const TEXTS: Record<Language, Texts> = {
  de: {
    locale: 'de-DE',
    title: 'Dateien',
    language: 'Sprache',
    loading: 'Die Dateien werden geladen.',
    empty: 'Der Ordner enthält noch keine Datei. Laden Sie eine Datei hoch.',
    uploadLabel: 'Datei zum Hochladen',
    uploadButton: 'Hochladen',
    uploading: 'Die Datei wird hochgeladen.',
    tooLarge: 'Die Datei ist größer als 25 MB und wird nicht gesendet.',
    uploadFailed: 'Das Hochladen ist fehlgeschlagen.',
    listCaption: 'Dateien im Ordner',
    colName: 'Name',
    colSize: 'Größe',
    colModified: 'Geändert',
    colActions: 'Aktionen',
    download: 'Herunterladen',
    check: 'Prüfen',
    checking: 'Die Datei wird geprüft.',
    valid: 'Gültig: ja',
    invalid: 'Gültig: nein',
    report: 'Prüfbericht',
    checkFailed: 'Die Prüfung ist fehlgeschlagen.',
    genericError: 'Die Anfrage ist fehlgeschlagen.',
    reload: 'Erneut laden',
    fileCount: (count) => (count === 1 ? '1 Datei' : `${count} Dateien`),
  },
  en: {
    locale: 'en-GB',
    title: 'Files',
    language: 'Language',
    loading: 'The files are loading.',
    empty: 'The folder has no file yet. Upload a file.',
    uploadLabel: 'File to upload',
    uploadButton: 'Upload',
    uploading: 'The file is uploading.',
    tooLarge: 'The file is larger than 25 MB and is not sent.',
    uploadFailed: 'The upload failed.',
    listCaption: 'Files in the folder',
    colName: 'Name',
    colSize: 'Size',
    colModified: 'Modified',
    colActions: 'Actions',
    download: 'Download',
    check: 'Check',
    checking: 'The file is being checked.',
    valid: 'Valid: yes',
    invalid: 'Valid: no',
    report: 'Check report',
    checkFailed: 'The check failed.',
    genericError: 'The request failed.',
    reload: 'Load again',
    fileCount: (count) => (count === 1 ? '1 file' : `${count} files`),
  },
}

/** German when the browser language starts with "de", else English. */
export function defaultLanguage(): Language {
  const language = typeof navigator === 'undefined' ? '' : (navigator.language ?? '')
  return language.toLowerCase().startsWith('de') ? 'de' : 'en'
}
