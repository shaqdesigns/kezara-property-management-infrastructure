// All visitor-facing wording and form choices live here, so copy can change without touching routes or views.
// Only list services you are registered and equipped to deliver.

const services = [
  {
    slug: 'property-management',
    division: 'PROPERTY_MANAGEMENT',
    title: 'Property Management',
    tagline: 'Rent collected, tenants handled, your asset looked after.',
    intro:
      'We manage residential blocks, estates and commercial buildings for landlords who want reliable income and fewer phone calls.',
    points: [
      'Tenant sourcing, vetting and lease administration',
      'Rent collection with monthly statements to the landlord',
      'Routine inspections with photo reports',
      'Maintenance coordinated through our own maintenance and construction teams',
      'Clear records for tax and compliance',
    ],
    serviceTypes: [
      'Residential block or estate management',
      'Commercial building management',
      'Single unit letting and management',
      'Tenant sourcing and vetting',
    ],
  },
  {
    slug: 'facilities-maintenance',
    division: 'FACILITIES',
    title: 'Facilities & Maintenance',
    tagline: 'Fixed fast, planned properly, one team to call.',
    intro:
      'From a leaking tap to a full planned-maintenance contract, we keep buildings safe, working and presentable.',
    points: [
      'Planned maintenance contracts for blocks and commercial buildings',
      'Breakdown repairs: plumbing, electrical, carpentry and painting',
      'Cleaning and compound care',
      'Emergency requests are flagged for immediate attention',
      'Every job logged, assigned and signed off',
    ],
    serviceTypes: [
      'Planned maintenance contract',
      'Repairs and breakdown call-outs',
      'Cleaning and compound care',
      'Painting and finishing',
    ],
  },
  {
    slug: 'construction-infrastructure',
    division: 'CONSTRUCTION',
    title: 'Construction & Infrastructure',
    tagline: 'Built properly, supervised closely, handed over on record.',
    intro:
      'We build, renovate and upgrade residential and commercial property, and supervise projects so owners know where their money goes.',
    points: [
      'Renovation and refurbishment of older buildings',
      'New residential and small commercial construction',
      'External works: perimeter walls, drainage and paving',
      'Project management and site supervision',
      'Milestone-based quotes and invoices',
    ],
    serviceTypes: [
      'Renovation and refurbishment',
      'New residential building',
      'Commercial fit-out',
      'External works (walls, drainage, paving)',
      'Project management and supervision',
    ],
  },
];

const options = {
  clientTypes: [
    ['LANDLORD', 'Landlord / property owner'],
    ['DEVELOPER', 'Developer'],
    ['BUSINESS', 'Business / institution'],
    ['OTHER', 'Other'],
  ],
  divisions: [
    ['PROPERTY_MANAGEMENT', 'Property management'],
    ['FACILITIES', 'Facilities & maintenance'],
    ['CONSTRUCTION', 'Construction & infrastructure'],
  ],
  propertyTypes: [
    ['RESIDENTIAL', 'Residential'],
    ['COMMERCIAL', 'Commercial'],
    ['MIXED', 'Mixed use'],
    ['LAND', 'Land / plot'],
  ],
  budgetRanges: [
    ['UNDER_500K', 'Under KES 500,000'],
    ['FROM_500K_TO_2M', 'KES 500,000 to 2 million'],
    ['FROM_2M_TO_10M', 'KES 2 to 10 million'],
    ['FROM_10M_TO_50M', 'KES 10 to 50 million'],
    ['OVER_50M', 'Over KES 50 million'],
    ['NOT_SURE', 'Not sure yet'],
  ],
  requesterRoles: [
    ['TENANT', 'Tenant'],
    ['LANDLORD', 'Landlord'],
    ['CARETAKER', 'Caretaker'],
    ['OTHER', 'Other'],
  ],
  categories: [
    ['PLUMBING', 'Plumbing / water'],
    ['ELECTRICAL', 'Electrical'],
    ['CARPENTRY', 'Carpentry / doors / windows'],
    ['PAINTING', 'Painting'],
    ['SECURITY', 'Gates / locks / security'],
    ['CLEANING', 'Cleaning'],
    ['LIFT_GENERATOR', 'Lift / generator'],
    ['STRUCTURAL', 'Cracks / roof / structure'],
    ['OTHER', 'Something else'],
  ],
  urgencies: [
    ['EMERGENCY', 'Emergency (flooding, no power to a whole block, safety risk)'],
    ['HIGH', 'Urgent (within a day or two)'],
    ['ROUTINE', 'Routine'],
  ],
};

module.exports = { services, options };
